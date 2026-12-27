/**
 * Archivo: Wso2AuthenticatedPrincipalTest.java. Modulo: certificados.
 * Pruebas del principal OAuth2: copia inmutable, filtrado de secretos y precedencia de presentacion.
 */
package ec.edu.espe.sigi.certificates.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Wso2AuthenticatedPrincipalTest {

    @Test
    void snapshotsIntrospectionAndKeepsPresentationPrecedence() {
        var nested = new LinkedHashMap<String, Object>();
        nested.put("nested", List.of("a", 1));
        var introspection = new LinkedHashMap<String, Object>();
        introspection.put("sub", "user-1");
        introspection.put("roles", new LinkedHashSet<>(Set.of("R1", "R2")));
        introspection.put("meta", nested);
        introspection.put("created", Instant.parse("2026-01-01T00:00:00Z"));
        introspection.put("amount", new BigDecimal("12.50"));

        var userInfo = new LinkedHashMap<String, Object>();
        userInfo.put("name", "Nombre UserInfo");
        userInfo.put("email", "user@espe.edu.ec");
        userInfo.put("token", "secret");
        userInfo.put("ignored", new int[] {1});
        var personal = new LinkedHashMap<String, Object>();
        personal.put("name", "Nombre Personal");
        personal.put("CEDULA", "0102030405");

        var principal = new Wso2AuthenticatedPrincipal("wso2-user", introspection, userInfo, personal,
                List.of(new SimpleGrantedAuthority("ROLE_ANALISTA")));

        assertEquals("wso2-user", principal.getName());
        assertEquals("user-1", principal.getAttributes().get("sub"));
        assertTrue(principal.getAttributes().get("roles") instanceof Set<?>);
        assertTrue(principal.getAttributes().get("meta") instanceof Map<?, ?>);
        assertEquals("wso2-user", principal.getName());
        assertThrows(UnsupportedOperationException.class,
                () -> principal.getAttributes().put("x", "y"));
        assertFalse(principal.getUserInfoAttributes().containsKey("token"));
        assertFalse(principal.getUserInfoAttributes().containsKey("ignored"));
        assertFalse(principal.getPersonalInfoAttributes().containsKey("secret"));
        assertEquals("Nombre Personal", principal.getPresentationAttribute("name"));
        assertEquals("user@espe.edu.ec", principal.getPresentationAttribute("email"));
        assertEquals("0102030405", principal.getPresentationAttribute("CEDULA"));
        assertEquals("user-1", principal.getPresentationAttribute("sub"));
        assertEquals(List.of("ROLE_ANALISTA"), principal.getAuthorities().stream()
                .map(a -> a.getAuthority()).toList());
    }

    @Test
    void presentationCopyFiltersComplexValuesAndInstant() {
        var userInfo = new LinkedHashMap<String, Object>();
        userInfo.put("name", List.of("no-scalar"));
        userInfo.put("email", Instant.parse("2026-01-01T00:00:00Z"));
        userInfo.put("family_name", "Pérez");
        var principal = new Wso2AuthenticatedPrincipal("u", Map.of("name", "Base"), userInfo, Map.of(),
                List.of());
        assertEquals("Base", principal.getPresentationAttribute("name"));
        assertEquals("Pérez", principal.getPresentationAttribute("family_name"));
        assertFalse(principal.getUserInfoAttributes().containsKey("name"));
        assertFalse(principal.getUserInfoAttributes().containsKey("email"));
    }

    @Test
    void rejectsSecretAttributesAndUnsupportedTypes() {
        assertThrows(BadOpaqueTokenException.class,
                () -> new Wso2AuthenticatedPrincipal("u", Map.of("access_token", "x"), Map.of(), Map.of(), List.of()));
        assertThrows(BadOpaqueTokenException.class,
                () -> new Wso2AuthenticatedPrincipal("u", Map.of("Client-Secret", "x"), Map.of(), Map.of(), List.of()));

        var badMapKey = new LinkedHashMap<Object, Object>();
        badMapKey.put(1, "value");
        var withBadMap = new LinkedHashMap<String, Object>();
        withBadMap.put("nested", badMapKey);
        assertThrows(BadOpaqueTokenException.class,
                () -> new Wso2AuthenticatedPrincipal("u", withBadMap, Map.of(), Map.of(), List.of()));

        assertThrows(BadOpaqueTokenException.class,
                () -> new Wso2AuthenticatedPrincipal("u", Map.of("obj", new Object()), Map.of(), Map.of(), List.of()));
        assertThrows(BadOpaqueTokenException.class,
                () -> new Wso2AuthenticatedPrincipal("u", Map.of("list", new ArrayList<>(List.of(new Object()))),
                        Map.of(), Map.of(), List.of()));
        assertEquals("value", Wso2AuthenticatedPrincipal.snapshot(Map.of("ok", "value")).get("ok"));
    }
}
