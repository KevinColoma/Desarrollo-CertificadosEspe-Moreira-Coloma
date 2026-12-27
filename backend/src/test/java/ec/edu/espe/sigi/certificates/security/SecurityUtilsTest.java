/**
 * Archivo: SecurityUtilsTest.java. Modulo: certificados.
 * Pruebas de lectura de usuario, nombre, correo, roles y atributos de presentacion.
 */
package ec.edu.espe.sigi.certificates.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityUtilsTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(Object principal, Collection<? extends GrantedAuthority> authorities,
                                     boolean authenticated) {
        if (authenticated) {
            SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities));
        } else {
            SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.unauthenticated(principal, null));
        }
    }

    private static OAuth2AuthenticatedPrincipal oauth(String name, Map<String, Object> attributes) {
        return new OAuth2AuthenticatedPrincipal() {
            @Override
            public String getName() {
                return name;
            }

            @Override
            public Map<String, Object> getAttributes() {
                return attributes;
            }

            @Override
            public Collection<? extends GrantedAuthority> getAuthorities() {
                return List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("PERM"));
            }
        };
    }

    @Test
    void emptyContextReturnsNeutralValues() {
        assertTrue(SecurityUtils.localPrincipal().isEmpty());
        assertNull(SecurityUtils.getUsername());
        assertNull(SecurityUtils.getDisplayName());
        assertNull(SecurityUtils.getEmail());
        assertNull(SecurityUtils.getPresentationAttribute("name"));
        assertNull(SecurityUtils.getPrincipal());
        assertTrue(SecurityUtils.getRoles().isEmpty());
    }

    @Test
    void unauthenticatedContextIsIgnored() {
        authenticate("anon", List.of(), false);
        assertNull(SecurityUtils.getUsername());
        assertNull(SecurityUtils.getPrincipal());
    }

    @Test
    void localPrincipalExposesIdentityAndRolesFromAuthorities() {
        var principal = new LocalPrincipal("carlos.andrade", 7101L, "Carlos Andrade", "carlos@espe.edu.ec",
                List.of("DOCENTE"), List.of("VIEW_OWN_CONTEXT"), false);
        authenticate(principal, List.of(new SimpleGrantedAuthority("ROLE_DOCENTE"),
                new SimpleGrantedAuthority("VIEW_OWN_CONTEXT")), true);

        assertEquals("carlos.andrade", SecurityUtils.localPrincipal().orElseThrow().username());
        assertEquals("carlos.andrade", SecurityUtils.getUsername());
        assertEquals("Carlos Andrade", SecurityUtils.getDisplayName());
        assertEquals("carlos@espe.edu.ec", SecurityUtils.getEmail());
        assertEquals(List.of("DOCENTE"), SecurityUtils.getRoles());
        assertNull(SecurityUtils.getPrincipal());
        assertNull(SecurityUtils.getPresentationAttribute("name"));
    }

    @Test
    void oauthPrincipalUsesClaimPrecedenceAndFallbacks() {
        var attrs = new LinkedHashMap<String, Object>();
        attrs.put("sub", "sub-1");
        attrs.put("preferred_username", "pref-user");
        attrs.put("given_name", "Ana");
        attrs.put("family_name", "Pérez");
        attrs.put("correo", "ana@espe.edu.ec");
        attrs.put("name", "Ana Pérez");
        authenticate(oauth("oauth-name", attrs), List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("PERM")), true);

        assertEquals("sub-1", SecurityUtils.getUsername());
        assertEquals("Ana Pérez", SecurityUtils.getDisplayName());
        assertEquals("ana@espe.edu.ec", SecurityUtils.getEmail());
        assertEquals("Ana Pérez", SecurityUtils.getPresentationAttribute("name"));
        assertEquals(List.of("USER"), SecurityUtils.getRoles());
        assertTrue(SecurityUtils.getPrincipal() != null);

        var second = new LinkedHashMap<String, Object>();
        second.put("preferred_username", "  pref-user  ");
        authenticate(oauth("oauth-name", second), List.of(), true);
        assertEquals("pref-user", SecurityUtils.getUsername());
        assertEquals("pref-user", SecurityUtils.getDisplayName());
        assertNull(SecurityUtils.getEmail());

        var third = new LinkedHashMap<String, Object>();
        third.put("username", "user-name");
        third.put("given_name", "SoloNombre");
        third.put("display_name", "Display");
        authenticate(oauth("oauth-name", third), List.of(), true);
        assertEquals("user-name", SecurityUtils.getUsername());
        assertEquals("Display", SecurityUtils.getDisplayName());

        var fourth = new LinkedHashMap<String, Object>();
        fourth.put("displayName", "Mostrado");
        fourth.put("family_name", "Apellido");
        authenticate(oauth("oauth-name", fourth), List.of(), true);
        assertEquals("Mostrado", SecurityUtils.getDisplayName());

        var fifth = new LinkedHashMap<String, Object>();
        fifth.put("family_name", "Apellido");
        authenticate(oauth("oauth-name", fifth), List.of(), true);
        assertEquals("oauth-name", SecurityUtils.getUsername());
        assertEquals("Apellido", SecurityUtils.getDisplayName());

        authenticate(oauth("oauth-name", Map.of()), List.of(), true);
        assertEquals("oauth-name", SecurityUtils.getUsername());
        assertEquals("oauth-name", SecurityUtils.getDisplayName());

        authenticate("plain", List.of(), true);
        assertEquals("plain", SecurityUtils.getUsername());
        assertEquals("plain", SecurityUtils.getDisplayName());
        assertNull(SecurityUtils.getEmail());
    }

    @Test
    void wso2PrincipalUsesPresentationAttributes() {
        var wso2 = new Wso2AuthenticatedPrincipal("wso2", Map.of("CEDULA", "0102030405", "name", "WSO2"),
                Map.of("email", "wso2@espe.edu.ec"), Map.of("name", "Presentacion", "secret", "no"),
                List.of(new SimpleGrantedAuthority("ROLE_X")));
        authenticate(wso2, List.of(), true);

        assertEquals("wso2", SecurityUtils.getUsername());
        assertEquals("Presentacion", SecurityUtils.getDisplayName());
        assertEquals("wso2@espe.edu.ec", SecurityUtils.getEmail());
        assertEquals("0102030405", SecurityUtils.getPresentationAttribute("CEDULA"));
        assertEquals("Presentacion", SecurityUtils.getPresentationAttribute("name"));
    }
}
