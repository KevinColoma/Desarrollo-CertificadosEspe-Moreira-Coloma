/**
 * Archivo: CustomOpaqueTokenIntrospector.java.
 * Modulo: certificados.
 * Que hace: valida tokens opacos contra WSO2 y construye el usuario autenticado.
 * Descripcion: conserva el mecanismo del proyecto de acuerdos y enriquece los datos con userinfo.
 */
package ec.edu.espe.sigi.certificates.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.security.oauth2.resource.OAuth2ResourceServerProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.NimbusOpaqueTokenIntrospector;
import org.springframework.security.oauth2.server.resource.introspection.OAuth2IntrospectionAuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestOperations;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CustomOpaqueTokenIntrospector implements OpaqueTokenIntrospector {

    private static final Logger log = LoggerFactory.getLogger(CustomOpaqueTokenIntrospector.class);
    private static final String DEFAULT_ROLE = "READER";
    private static final String ROLE_PREFIX = "ROLE_";

    private final RestTemplateBuilder builder;
    private final OAuth2ResourceServerProperties.Opaquetoken properties;
    private final boolean validateClientId;
    private final String frontendClientId;
    private final String userInfoUrl;
    private final String personalInfoUrl;

    public CustomOpaqueTokenIntrospector(
            RestTemplateBuilder builder,
            OAuth2ResourceServerProperties properties,
            boolean validateClientId,
            String frontendClientId,
            String userInfoUrl,
            String personalInfoUrl) {
        this.builder = builder;
        this.properties = properties.getOpaquetoken();
        this.validateClientId = validateClientId;
        this.frontendClientId = frontendClientId;
        this.userInfoUrl = userInfoUrl;
        this.personalInfoUrl = personalInfoUrl;
    }

    @Override
    public OAuth2AuthenticatedPrincipal introspect(String token) {
        String credentials = properties.getClientId() + ":" + properties.getClientSecret();
        String encodedCredentials = Base64.getEncoder().encodeToString(credentials.getBytes());

        RestOperations introspectionClient = builder
                .defaultHeader("Authorization", "Basic " + encodedCredentials)
                .setConnectTimeout(Duration.ofSeconds(30))
                .setReadTimeout(Duration.ofSeconds(30))
                .build();

        OAuth2AuthenticatedPrincipal principal = new NimbusOpaqueTokenIntrospector(
                properties.getIntrospectionUri(),
                introspectionClient
        ).introspect(token);

        if (validateClientId) {
            validateClient(principal);
        }

        Map<String, Object> attributes = new LinkedHashMap<>(principal.getAttributes());
        attributes.putAll(fetchUserInfo(token));
        attributes.putAll(fetchPersonalInfo(token));

        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        for (String role : extractRoles(attributes)) {
            String roleName = role.toUpperCase();
            if (roleName.startsWith(ROLE_PREFIX)) {
                roleName = roleName.substring(ROLE_PREFIX.length());
            }
            authorities.add(new SimpleGrantedAuthority(ROLE_PREFIX + roleName));
        }
        if (authorities.isEmpty()) {
            authorities.add(new SimpleGrantedAuthority(ROLE_PREFIX + DEFAULT_ROLE));
        }

        return new OAuth2IntrospectionAuthenticatedPrincipal(attributes, authorities);
    }

    private Map<String, Object> fetchPersonalInfo(String token) {
        if (personalInfoUrl == null || personalInfoUrl.isBlank()) {
            return Map.of();
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(token);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            RestOperations personalInfoClient = builder
                    .setConnectTimeout(Duration.ofSeconds(30))
                    .setReadTimeout(Duration.ofSeconds(30))
                    .build();

            ResponseEntity<Map<String, Object>> response = personalInfoClient.exchange(
                    personalInfoUrl,
                    HttpMethod.GET,
                    entity,
                    new ParameterizedTypeReference<>() {
                    }
            );

            return response.getBody() == null ? Map.of() : new LinkedHashMap<>(response.getBody());
        } catch (RestClientException ex) {
            log.warn("No se pudo obtener la informacion personal institucional: {}", ex.getMessage());
            return Map.of();
        }
    }

    private Map<String, Object> fetchUserInfo(String token) {
        if (userInfoUrl == null || userInfoUrl.isBlank()) {
            return Map.of();
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(token);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            RestOperations userInfoClient = builder
                    .setConnectTimeout(Duration.ofSeconds(30))
                    .setReadTimeout(Duration.ofSeconds(30))
                    .build();

            ResponseEntity<Map<String, Object>> response = userInfoClient.exchange(
                    userInfoUrl,
                    HttpMethod.GET,
                    entity,
                    new ParameterizedTypeReference<>() {
                    }
            );

            if (response.getBody() == null) {
                return Map.of();
            }
            return new LinkedHashMap<>(response.getBody());
        } catch (RestClientException ex) {
            log.warn("No se pudo obtener userinfo de WSO2: {}", ex.getMessage());
            return Map.of();
        }
    }

    private void validateClient(OAuth2AuthenticatedPrincipal principal) {
        Object clientId = principal.getAttribute("client_id");
        if (clientId == null || frontendClientId.isBlank() || !frontendClientId.equals(clientId.toString())) {
            throw new IllegalStateException("El client id del token no coincide con el configurado.");
        }
    }

    private List<String> extractRoles(Map<String, Object> attributes) {
        Set<String> roles = new LinkedHashSet<>();
        addValues(roles, attributes.get("roles"));
        addValues(roles, attributes.get("groups"));
        addValues(roles, attributes.get("authorities"));

        Object realmAccess = attributes.get("realm_access");
        if (realmAccess instanceof Map<?, ?> realmMap) {
            addValues(roles, realmMap.get("roles"));
        }

        return new ArrayList<>(roles);
    }

    private void addValues(Set<String> target, Object value) {
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                addValue(target, item);
            }
        } else {
            addValue(target, value);
        }
    }

    private void addValue(Set<String> target, Object value) {
        if (value == null) {
            return;
        }
        String text = value.toString().trim();
        if (text.isBlank()) {
            return;
        }
        for (String part : text.split("[,\\s]+")) {
            if (!part.isBlank()) {
                target.add(part.trim());
            }
        }
    }
}
