/**
 * Archivo: AdminUserController.java. Modulo: certificados.
 * Endpoints protegidos del panel de administracion para usuarios, roles y permisos.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminUserDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.AdminUserService;
import ec.edu.espe.sigi.certificates.security.LocalAccessControl;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1.0/private/admin")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    @GetMapping("/users")
    public List<AdminUserDTO.UserView> users() {
        return service.listUsers();
    }

    @GetMapping("/users/available-persons")
    public List<AdminUserDTO.AvailablePerson> availablePersons(@RequestParam(required = false) String q) {
        return service.availablePersons(q);
    }

    @PostMapping("/users")
    public ResponseEntity<AdminUserDTO.UserView> create(@RequestBody AdminUserDTO.CreateUserRequest request,
                                                        HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createUser(request, actor, http.getRemoteAddr()));
    }

    @PutMapping("/users/{id}/roles")
    public AdminUserDTO.UserView updateRoles(@PathVariable long id,
                                             @RequestBody AdminUserDTO.UpdateRolesRequest request,
                                             HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.updateRoles(id, request == null ? null : request.roleIds(), actor, http.getRemoteAddr());
    }

    @PutMapping("/users/{id}/status")
    public AdminUserDTO.UserView updateStatus(@PathVariable long id,
                                              @RequestBody AdminUserDTO.UpdateStatusRequest request,
                                              HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.updateStatus(id, request == null ? null : request.status(), actor, http.getRemoteAddr());
    }

    @PostMapping("/users/{id}/reset-password")
    public AdminUserDTO.ResetPasswordResult resetPassword(@PathVariable long id,
                                                          @RequestBody(required = false) AdminUserDTO.ResetPasswordRequest request,
                                                          HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.resetPassword(id, request == null ? null : request.newPassword(), actor, http.getRemoteAddr());
    }

    @GetMapping("/roles")
    public List<AdminUserDTO.RoleView> roles() {
        return service.listRoles();
    }

    @PostMapping("/roles")
    public ResponseEntity<AdminUserDTO.RoleView> createRole(@RequestBody AdminUserDTO.CreateRoleRequest request,
                                                           HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createRole(request, actor, http.getRemoteAddr()));
    }

    @DeleteMapping("/roles/{id}")
    public ResponseEntity<Void> deleteRole(@PathVariable long id, HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        service.deleteRole(id, actor, http.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/permissions")
    public List<AdminUserDTO.PermissionView> permissions() {
        return service.listPermissions();
    }

    @PutMapping("/roles/{id}/permissions")
    public AdminUserDTO.RoleView updateRolePermissions(
            @PathVariable long id, @RequestBody AdminUserDTO.UpdateRolePermissionsRequest request,
            HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.updateRolePermissions(id, request == null ? null : request.permissionIds(), actor,
                http.getRemoteAddr());
    }
}
