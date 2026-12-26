/**
 * Archivo: SecurityUtils.java. Modulo: certificados.
 * Obtiene usuario, datos y roles desde el contexto de seguridad (local o tokens OAuth2 de WSO2).
 */
package ec.edu.espe.sigi.certificates.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;

import java.util.List;
import java.util.Optional;

public final class SecurityUtils {

    private static final String ROLE_PREFIX = "ROLE_";

    private SecurityUtils() {
    }

    public static Optional<LocalPrincipal> localPrincipal() {
        Authentication auth = getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LocalPrincipal local) {
            return Optional.of(local);
        }
        return Optional.empty();
    }

    public static String getUsername() {
        Authentication auth = getAuthentication();
        if (auth == null) {
            return null;
        }
        if (auth.getPrincipal() instanceof LocalPrincipal local) {
            return local.username();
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
        Authentication auth = getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LocalPrincipal local) {
            return local.displayName();
        }
        OAuth2AuthenticatedPrincipal principal = getPrincipal();
        if (principal == null) {
            return getUsername();
        }

        String name = presentationAttribute("name", "display_name", "displayName", "preferred_username");
        if (name != null) {
            return name;
        }

        String givenName = presentationAttribute("given_name");
        String familyName = presentationAttribute("family_name");
        if (givenName != null || familyName != null) {
            return ((givenName != null ? givenName : "") + " "
                    + (familyName != null ? familyName : "")).trim();
        }

        return getUsername();
    }

    public static String getEmail() {
        Authentication auth = getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LocalPrincipal local) {
            return local.email();
        }
        OAuth2AuthenticatedPrincipal principal = getPrincipal();
        return principal != null ? presentationAttribute("email", "mail", "correo") : null;
    }

    /** Solo presentacion; no usar para resolver titulares ni permisos. */
    public static Object getPresentationAttribute(String key) {
        var principal = getPrincipal();
        if (principal instanceof Wso2AuthenticatedPrincipal wso2) {
            return wso2.getPresentationAttribute(key);
        }
        return principal == null ? null : principal.getAttribute(key);
    }

    private static String presentationAttribute(String... keys) {
        for (String key : keys) {
            Object value = getPresentationAttribute(key);
            if (value != null && !value.toString().isBlank()) {
                return value.toString().trim();
            }
        }
        return null;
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
