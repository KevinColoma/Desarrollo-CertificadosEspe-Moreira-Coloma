/**
 * Archivo: SecurityUtils.java.
 * Modulo: certificados.
 * Que hace: obtiene el usuario, sus datos y sus roles desde el contexto de seguridad.
 * Descripcion: funciona tanto con autenticacion simulada como con tokens OAuth2 de WSO2.
 */
package ec.edu.espe.sigi.certificates.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;

import java.util.List;

public final class SecurityUtils {

    private static final String ROLE_PREFIX = "ROLE_";

    private SecurityUtils() {
    }

    public static String getUsername() {
        Authentication auth = getAuthentication();
        if (auth == null) {
            return null;
        }
        OAuth2AuthenticatedPrincipal principal = getPrincipal();
        if (principal != null) {
            String username = attribute(principal, "sub", "preferred_username", "username");
            if (username != null) {
                return username;
            }
        }
        return auth.getName();
    }

    public static String getDisplayName() {
        OAuth2AuthenticatedPrincipal principal = getPrincipal();
        if (principal == null) {
            return getUsername();
        }

        String name = attribute(principal, "name", "display_name", "displayName", "preferred_username");
        if (name != null) {
            return name;
        }

        String givenName = attribute(principal, "given_name");
        String familyName = attribute(principal, "family_name");
        if (givenName != null || familyName != null) {
            return ((givenName != null ? givenName : "") + " "
                    + (familyName != null ? familyName : "")).trim();
        }

        return getUsername();
    }

    public static String getEmail() {
        OAuth2AuthenticatedPrincipal principal = getPrincipal();
        return principal != null ? attribute(principal, "email", "mail", "correo") : null;
    }

    public static List<String> getRoles() {
        Authentication auth = getAuthentication();
        if (auth == null) {
            return List.of();
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .toList();
    }

    public static OAuth2AuthenticatedPrincipal getPrincipal() {
        Authentication auth = getAuthentication();
        if (auth == null) {
            return null;
        }
        Object principal = auth.getPrincipal();
        return principal instanceof OAuth2AuthenticatedPrincipal oauthPrincipal ? oauthPrincipal : null;
    }

    private static Authentication getAuthentication() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() ? auth : null;
    }

    private static String attribute(OAuth2AuthenticatedPrincipal principal, String... keys) {
        for (String key : keys) {
            Object value = principal.getAttribute(key);
            if (value != null && !value.toString().isBlank()) {
                return value.toString().trim();
            }
        }
        return null;
    }
}
