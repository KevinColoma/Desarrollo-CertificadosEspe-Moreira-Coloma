/**
 * Archivo: LocalPrincipal.java. Modulo: certificados.
 * Identidad autenticada mediante credenciales locales (USUARIO + PERSONA + RBAC).
 */
package ec.edu.espe.sigi.certificates.security;

import java.security.Principal;
import java.util.List;

public record LocalPrincipal(String username, long personId, String displayName, String email,
                             List<String> roles, List<String> permissions, boolean mustChangePassword)
        implements Principal {

    public LocalPrincipal {
        roles = List.copyOf(roles);
        permissions = List.copyOf(permissions);
    }

    @Override
    public String getName() {
        return username;
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
