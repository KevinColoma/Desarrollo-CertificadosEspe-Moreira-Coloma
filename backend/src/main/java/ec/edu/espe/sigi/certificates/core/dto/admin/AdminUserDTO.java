/**
 * Archivo: AdminUserDTO.java. Modulo: certificados.
 * Contratos del panel de administracion para usuarios, roles y permisos.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDateTime;
import java.util.List;

public final class AdminUserDTO {

    private AdminUserDTO() {
    }

    public record RoleRef(long id, String name) {
    }

    public record UserView(long id, long personId, String personName, String identification, String email,
                           String username, String status, boolean mustChangePassword, int failedAttempts,
                           LocalDateTime lockedUntil, LocalDateTime lastAccess, List<RoleRef> roles) {
    }

    public record AvailablePerson(long personId, String identification, String fullName, String email) {
    }

    public record CreateUserRequest(Long personId, String username, String password, Boolean mustChangePassword,
                                    List<Long> roleIds) {
    }

    public record UpdateRolesRequest(List<Long> roleIds) {
    }

    public record UpdateStatusRequest(String status) {
    }

    public record ResetPasswordRequest(String newPassword) {
    }

    public record ResetPasswordResult(String username, String temporaryPassword) {
    }

    public record PermissionView(long id, String code, String description, String status) {
    }

    public record RoleView(long id, String name, String description, List<PermissionView> permissions,
                           long assignedPersons) {
    }

    public record CreateRoleRequest(String name, String description) {
    }

    public record UpdateRolePermissionsRequest(List<Long> permissionIds) {
    }
}
