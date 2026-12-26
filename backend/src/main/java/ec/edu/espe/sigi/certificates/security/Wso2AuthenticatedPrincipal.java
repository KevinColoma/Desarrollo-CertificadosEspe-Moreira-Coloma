/**
 * Principal OAuth2 con evidencia de introspeccion separada de datos de presentacion.
 * No acredita una PERSONA ni concede permisos 4C.
 */
package ec.edu.espe.sigi.certificates.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Wso2AuthenticatedPrincipal implements OAuth2AuthenticatedPrincipal {

    // Solo los campos consumidos para presentacion; nunca una lista de claims de confianza.
    private static final Set<String> PRESENTATION_KEYS = Set.of(
            "name", "display_name", "displayName", "given_name", "family_name",
            "email", "mail", "correo",
            "USER_ID", "user_id", "userId", "employee_number",
            "CEDULA", "cedula", "IDENTIFICACION", "identificacion",
            "CORREO_PERSONAL", "correoPersonal", "personal_email",
            "TIPO", "tipo", "person_type", "UBICACION", "ubicacion", "location",
            "GRADO", "grado", "degree", "ESCALAFON", "escalafon", "scale",
            "NACIONALIDAD", "nacionalidad", "nationality", "SEXO", "sexo", "gender",
            "URLFOTO", "urlfoto", "photoUrl", "picture");
    private static final Set<String> SECRET_KEYS = Set.of(
            "token", "accesstoken", "refreshtoken", "idtoken", "bearertoken",
            "clientsecret", "password", "secret", "authorization", "credentials");

    private final String name;
    private final Map<String, Object> introspectionAttributes;
    private final Map<String, Object> userInfoAttributes;
    private final Map<String, Object> personalInfoAttributes;
    private final List<GrantedAuthority> authorities;

    // Solo el adaptador de autenticacion del host construye este tipo.
    Wso2AuthenticatedPrincipal(String name, Map<String, Object> introspection,
                               Map<String, Object> userInfo, Map<String, Object> personalInfo,
                               Collection<? extends GrantedAuthority> authorities) {
        this.name = name;
        this.introspectionAttributes = snapshot(introspection);
        this.userInfoAttributes = presentationCopy(userInfo);
        this.personalInfoAttributes = presentationCopy(personalInfo);
        this.authorities = authorities.stream()
                .<GrantedAuthority>map(authority -> new SimpleGrantedAuthority(authority.getAuthority()))
                .toList();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return introspectionAttributes;
    }

    public Map<String, Object> getIntrospectionAttributes() {
        return introspectionAttributes;
    }

    public Map<String, Object> getUserInfoAttributes() {
        return userInfoAttributes;
    }

    public Map<String, Object> getPersonalInfoAttributes() {
        return personalInfoAttributes;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    /** Vista visual: conserva la precedencia anterior solo para campos permitidos. */
    public Object getPresentationAttribute(String key) {
        if (!PRESENTATION_KEYS.contains(key)) {
            return introspectionAttributes.get(key);
        }
        if (personalInfoAttributes.containsKey(key)) {
            return personalInfoAttributes.get(key);
        }
        if (userInfoAttributes.containsKey(key)) {
            return userInfoAttributes.get(key);
        }
        return introspectionAttributes.get(key);
    }

    private static Map<String, Object> presentationCopy(Map<String, Object> source) {
        Map<String, Object> copy = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            // No conservar cuerpos arbitrarios ni claims de seguridad.
            if (PRESENTATION_KEYS.contains(key) && isScalar(value) && !(value instanceof Instant)) {
                copy.put(key, value);
            }
        });
        return Collections.unmodifiableMap(copy);
    }

    static Map<String, Object> snapshot(Map<String, Object> source) {
        Map<String, Object> copy = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            String normalized = key.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
            if (SECRET_KEYS.contains(normalized)) {
                throw new BadOpaqueTokenException("Unexpected credential in introspection attributes.");
            }
            copy.put(key, freeze(value));
        });
        return Collections.unmodifiableMap(copy);
    }

    private static Object freeze(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                if (!(key instanceof String text)) {
                    throw new BadOpaqueTokenException("Unsupported introspection attribute type.");
                }
                copy.put(text, item);
            });
            return snapshot(copy);
        }
        if (value instanceof Set<?> set) {
            Set<Object> copy = new LinkedHashSet<>();
            set.forEach(item -> copy.add(freeze(item)));
            return Collections.unmodifiableSet(copy);
        }
        if (value instanceof Collection<?> collection) {
            List<Object> copy = new ArrayList<>();
            collection.forEach(item -> copy.add(freeze(item)));
            return Collections.unmodifiableList(copy);
        }
        if (isScalar(value)) {
            return value;
        }
        throw new BadOpaqueTokenException("Unsupported introspection attribute type.");
    }

    private static boolean isScalar(Object value) {
        return value == null || value instanceof String || value instanceof Boolean
                || value instanceof Byte || value instanceof Short || value instanceof Integer
                || value instanceof Long || value instanceof Float || value instanceof Double
                || value instanceof BigInteger || value instanceof BigDecimal || value instanceof Instant;
    }
}
