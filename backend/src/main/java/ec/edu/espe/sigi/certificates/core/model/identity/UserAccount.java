/**
 * Archivo: UserAccount.java. Modulo: certificados.
 * Cuenta local vinculada a PERSONA con roles y permisos efectivos del RBAC.
 */
package ec.edu.espe.sigi.certificates.core.model.identity;

import java.time.LocalDateTime;
import java.util.List;

public record UserAccount(long idUsuario, long idPersona, String username, String displayName, String email,
                          String passwordHash, String status, boolean mustChangePassword, int failedAttempts,
                          LocalDateTime lockedUntil, List<String> roles, List<String> permissions) {

    public static final String STATUS_ACTIVE = "ACTIVO";
    public static final String STATUS_INACTIVE = "INACTIVO";
    public static final String STATUS_BLOCKED = "BLOQUEADO";

    public UserAccount {
        roles = roles == null ? List.of() : List.copyOf(roles);
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }

    public boolean isActive() {
        return STATUS_ACTIVE.equals(status);
    }

    public boolean isLocked(LocalDateTime now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }
}
