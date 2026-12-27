/**
 * Archivo: AdminUserServiceTest.java. Modulo: certificados.
 * Pruebas unitarias de administracion de usuarios: creacion, autoproteccion y reset de clave.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminUserDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import ec.edu.espe.sigi.certificates.core.repository.admin.AdminUserRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import ec.edu.espe.sigi.certificates.security.LocalAuthService;
import ec.edu.espe.sigi.certificates.security.LocalPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    private UserAccountRepository accounts;
    @Mock
    private AdminUserRepository repository;
    @Mock
    private LocalAuthService authService;
    @Mock
    private AuditService audit;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private AdminUserService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC);
        service = new AdminUserService(accounts, repository, encoder, authService, audit, clock);
    }

    private UserAccount account(long id, long personId, String username) {
        return new UserAccount(id, personId, username, "Persona " + username, null,
                encoder.encode("Demo123*"), UserAccount.STATUS_ACTIVE, false, 0, null,
                List.of("DOCENTE"), List.of("VIEW_OWN_CONTEXT"));
    }

    @Test
    void preventsSelfDeactivation() {
        when(accounts.findById(1L)).thenReturn(Optional.of(account(1L, 7606L, "admin")));

        var failure = assertThrows(BusinessException.class,
                () -> service.updateStatus(1L, "INACTIVO", "admin", "127.0.0.1"));

        assertTrue(failure.getMessage().contains("propia cuenta"));
        verify(accounts, never()).updateStatus(anyLong(), anyString(), any());
    }

    @Test
    void resetPasswordWithoutValueGeneratesTemporaryCompliantPassword() {
        when(accounts.findById(5L)).thenReturn(Optional.of(account(5L, 7505L, "fernando.jacome")));
        when(accounts.updatePassword(eq(5L), anyString(), eq(true))).thenReturn(1);

        var result = service.resetPassword(5L, null, "admin", "127.0.0.1");

        assertEquals("fernando.jacome", result.username());
        assertNotNull(result.temporaryPassword());
        assertTrue(result.temporaryPassword().length() >= 8);
        verify(authService).validateNewPassword(result.temporaryPassword(), "fernando.jacome");
        verify(audit).writeEvent("admin", null, "USUARIO_CLAVE_RESTABLECIDA", "USUARIO", "5",
                "Contraseña restablecida con cambio obligatorio", "127.0.0.1");
    }

    @Test
    void createUserRejectsDuplicatePersonAndInvalidUsername() {
        when(repository.personExists(7101L)).thenReturn(true);
        when(repository.personAlreadyHasUser(7101L)).thenReturn(true);

        assertThrows(BusinessException.class, () -> service.createUser(new AdminUserDTO.CreateUserRequest(
                7101L, "carlos.andrade", "Demo2026*", false, List.of()), "admin", "127.0.0.1"));
        assertThrows(BusinessException.class, () -> service.createUser(new AdminUserDTO.CreateUserRequest(
                7101L, "Usuario Inválido", "Demo2026*", false, List.of()), "admin", "127.0.0.1"));
        verify(accounts, never()).create(any());
    }

    @Test
    void updateRolesPreventsRemovingOwnAdministrationAccess() {
        when(accounts.findById(1L)).thenReturn(Optional.of(account(1L, 7606L, "admin")));
        when(repository.roleExists(1L)).thenReturn(true);
        when(repository.findPermissions()).thenReturn(List.of(
                new AdminUserDTO.PermissionView(9L, "ADMIN_PANEL", "Administración", "ACTIVO")));
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(6L, "SUPERADMIN", "Superadmin", List.of(9L)),
                new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of())));

        var failure = assertThrows(BusinessException.class,
                () -> service.updateRoles(1L, List.of(1L), "admin", "127.0.0.1"));

        assertTrue(failure.getMessage().contains("acceso de administración"));
        verify(repository, never()).replacePersonRoles(anyLong(), anyList());
    }

    @Test
    void nonSuperAdminCannotCreateSuperAdminUser() {
        when(repository.personExists(7505L)).thenReturn(true);
        when(repository.personAlreadyHasUser(7505L)).thenReturn(false);
        when(accounts.usernameExists("nuevo.super", null)).thenReturn(false);
        when(repository.roleExists(6L)).thenReturn(true);
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(6L, "SUPERADMIN", "Superadmin", List.of(9L))));
        var principal = new LocalPrincipal("gestor", 7601L, "Gestor", null, List.of("ADMINISTRADOR"),
                List.of("ADMIN_PANEL"), false);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
        try {
            var failure = assertThrows(BusinessException.class, () -> service.createUser(
                    new AdminUserDTO.CreateUserRequest(7505L, "nuevo.super", "Demo2026*", false, List.of(6L)),
                    "gestor", "127.0.0.1"));
            assertTrue(failure.getMessage().contains("Solo un SUPERADMIN"));
            verify(accounts, never()).create(any());
            verify(repository, never()).replacePersonRoles(anyLong(), anyList());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void createRoleValidatesNameAndPersistsIt() {
        when(repository.roleNameExists("SOPORTE")).thenReturn(false);
        when(repository.createRole("SOPORTE", "Soporte técnico")).thenReturn(7L);
        when(repository.findPermissions()).thenReturn(List.of());
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(7L, "SOPORTE", "Soporte técnico", List.of())));

        var created = service.createRole(new AdminUserDTO.CreateRoleRequest(" soporte ", "Soporte técnico"),
                "admin", "127.0.0.1");

        assertEquals("SOPORTE", created.name());
        verify(audit).writeEvent("admin", null, "ROL_CREADO", "ROL", "7", "Rol SOPORTE creado", "127.0.0.1");

        assertThrows(BusinessException.class, () -> service.createRole(
                new AdminUserDTO.CreateRoleRequest("rol con espacios", "x"), "admin", "127.0.0.1"));
        when(repository.roleNameExists("SOPORTE")).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.createRole(
                new AdminUserDTO.CreateRoleRequest("SOPORTE", "duplicado"), "admin", "127.0.0.1"));
    }

    @Test
    void deleteRoleRejectsSuperAdminAndAssignedRoles() {
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(6L, "SUPERADMIN", "Superadmin", List.of()),
                new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of()),
                new AdminUserRepository.RoleRow(7L, "SOPORTE", "Soporte", List.of())));
        when(repository.countRoleAssignments(1L)).thenReturn(3L);
        when(repository.countRoleAssignments(7L)).thenReturn(0L);
        when(repository.deleteRole(7L)).thenReturn(1);

        var superAdmin = assertThrows(BusinessException.class,
                () -> service.deleteRole(6L, "admin", "127.0.0.1"));
        assertTrue(superAdmin.getMessage().contains("SUPERADMIN"));
        var assigned = assertThrows(BusinessException.class,
                () -> service.deleteRole(1L, "admin", "127.0.0.1"));
        assertTrue(assigned.getMessage().contains("3 persona(s)"));
        verify(repository, never()).deleteRole(1L);
        verify(repository, never()).deleteRole(6L);

        service.deleteRole(7L, "admin", "127.0.0.1");
        verify(repository).deleteRole(7L);
        verify(audit).writeEvent("admin", null, "ROL_ELIMINADO", "ROL", "7", "Rol SOPORTE eliminado", "127.0.0.1");

        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.deleteRole(99L, "admin", "127.0.0.1"));
    }

    @Test
    void deleteRoleHandlesConcurrentAssignmentOrDeletion() {
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(7L, "SOPORTE", "Soporte", List.of()),
                new AdminUserRepository.RoleRow(8L, "TEMPORAL", "Temporal", List.of())));
        when(repository.countRoleAssignments(7L)).thenReturn(0L, 2L);
        when(repository.deleteRole(7L)).thenReturn(0);
        when(repository.countRoleAssignments(8L)).thenReturn(0L);
        when(repository.deleteRole(8L)).thenReturn(0);

        var assignedMeanwhile = assertThrows(BusinessException.class,
                () -> service.deleteRole(7L, "admin", "127.0.0.1"));
        assertTrue(assignedMeanwhile.getMessage().contains("personas asignadas"));

        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.deleteRole(8L, "admin", "127.0.0.1"));

        verify(audit, never()).writeEvent(any(), any(), eq("ROL_ELIMINADO"), any(), any(), any(), any());
    }

    @Test
    void updateRolePermissionsValidatesRoleAndRecalculatesRoleList() {
        when(repository.roleExists(99L)).thenReturn(false);
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.updateRolePermissions(99L, List.of(17L), "admin", "127.0.0.1"));

        when(repository.roleExists(1L)).thenReturn(true);
        when(repository.permissionExists(17L)).thenReturn(true);
        when(repository.findPermissions()).thenReturn(List.of(
                new AdminUserDTO.PermissionView(17L, "ADMIN_PANEL", "Administración", "ACTIVO")));
        when(repository.findRoles()).thenReturn(
                List.of(new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of(17L))),
                List.of());
        when(repository.countAssignmentsByRole()).thenReturn(java.util.Map.of());

        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.updateRolePermissions(1L, List.of(17L), "admin", "127.0.0.1"));
        verify(repository).replaceRolePermissions(1L, List.of(17L));
    }

    @Test
    void createUserPersistsAccountAndAudits() {
        when(repository.personExists(7505L)).thenReturn(true);
        when(repository.personAlreadyHasUser(7505L)).thenReturn(false);
        when(accounts.usernameExists("nuevo.usuario", null)).thenReturn(false);
        when(repository.roleExists(1L)).thenReturn(true);
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of())));
        when(accounts.create(any())).thenReturn(44L);
        when(repository.findUsers()).thenReturn(List.of(
                new AdminUserRepository.UserRow(44L, 7505L, "Persona", "ID", null, "nuevo.usuario",
                        "ACTIVO", true, 0, null, null, List.of())));

        var created = service.createUser(new AdminUserDTO.CreateUserRequest(
                7505L, "nuevo.usuario", "Demo2026*", true, List.of(1L)), "admin", "127.0.0.1");

        assertEquals("nuevo.usuario", created.username());
        verify(repository).replacePersonRoles(7505L, List.of(1L));
        verify(audit).writeEvent("admin", null, "USUARIO_CREADO", "USUARIO", "44",
                "Cuenta nuevo.usuario creada para persona 7505", "127.0.0.1");
    }

    @Test
    void updateRolesAndStatusTouchExistingAccounts() {
        when(accounts.findById(9L)).thenReturn(Optional.of(account(9L, 7101L, "otro.usuario")));
        when(repository.roleExists(1L)).thenReturn(true);
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of())));
        when(repository.findUsers()).thenReturn(List.of(
                new AdminUserRepository.UserRow(9L, 7101L, "Persona", "ID", null, "otro.usuario",
                        "ACTIVO", false, 0, null, null, List.of())));
        when(accounts.updateStatus(eq(9L), eq("INACTIVO"), any(java.time.LocalDateTime.class))).thenReturn(1);

        service.updateRoles(9L, List.of(1L), "admin", "127.0.0.1");
        service.updateStatus(9L, "inactivo", "admin", "127.0.0.1");

        verify(repository).replacePersonRoles(7101L, List.of(1L));
        verify(audit).writeEvent("admin", null, "USUARIO_ROLES_ACTUALIZADOS", "USUARIO", "9",
                "Roles asignados: [1]", "127.0.0.1");
        verify(audit).writeEvent("admin", null, "USUARIO_ESTADO_ACTUALIZADO", "USUARIO", "9",
                "Estado INACTIVO", "127.0.0.1");
    }

    @Test
    void listRolesIncludesAssignedPersons() {
        when(repository.findPermissions()).thenReturn(List.of());
        when(repository.countAssignmentsByRole()).thenReturn(java.util.Map.of(1L, 3L));
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of()),
                new AdminUserRepository.RoleRow(7L, "SOPORTE", "Soporte", List.of())));

        var roles = service.listRoles();

        assertEquals(3L, roles.stream().filter(r -> r.id() == 1L).findFirst().orElseThrow().assignedPersons());
        assertEquals(0L, roles.stream().filter(r -> r.id() == 7L).findFirst().orElseThrow().assignedPersons());
    }

    @Test
    void nonSuperAdminCannotAssignSuperAdminRole() {
        when(accounts.findById(9L)).thenReturn(Optional.of(account(9L, 7101L, "otro.usuario")));
        when(repository.roleExists(6L)).thenReturn(true);
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(6L, "SUPERADMIN", "Superadmin", List.of(9L))));
        var principal = new LocalPrincipal("gestor", 7601L, "Gestor", null, List.of("ADMINISTRADOR"),
                List.of("ADMIN_PANEL"), false);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
        try {
            var failure = assertThrows(BusinessException.class,
                    () -> service.updateRoles(9L, List.of(6L), "gestor", "127.0.0.1"));
            assertTrue(failure.getMessage().contains("Solo un SUPERADMIN"));
            verify(repository, never()).replacePersonRoles(anyLong(), anyList());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void listUsersAvailablePersonsAndPermissionsDelegate() {
        when(repository.findUsers()).thenReturn(List.of(new AdminUserRepository.UserRow(1L, 7606L,
                "Administrador", "ADMIN-SISTEMA", null, "admin", "ACTIVO", false, 0, null, null, List.of())));
        when(repository.findAvailablePersons("ana")).thenReturn(List.of());
        when(repository.findPermissions()).thenReturn(List.of(
                new AdminUserDTO.PermissionView(17L, "ADMIN_PANEL", "Administración", "ACTIVO")));

        assertEquals(1, service.listUsers().size());
        assertTrue(service.availablePersons("ana").isEmpty());
        assertEquals(1, service.listPermissions().size());
    }

    @Test
    void createUserRejectsInvalidPersonDataUsernameAndPassword() {
        assertThrows(BusinessException.class, () -> service.createUser(null, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.createUser(
                new AdminUserDTO.CreateUserRequest(null, "usuario", "Demo2026*", true, List.of()), "admin", "ip"));
        when(repository.personExists(7506L)).thenReturn(false);
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.createUser(new AdminUserDTO.CreateUserRequest(7506L, "usuario.uno", "Demo2026*", true,
                        List.of()), "admin", "ip"));
        when(repository.personExists(7505L)).thenReturn(true);
        when(repository.personAlreadyHasUser(7505L)).thenReturn(false);
        when(accounts.usernameExists("usuario.dos", null)).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.createUser(new AdminUserDTO.CreateUserRequest(
                7505L, "usuario.dos", "Demo2026*", true, List.of()), "admin", "ip"));
        when(accounts.usernameExists("usuario.tres", null)).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.createUser(new AdminUserDTO.CreateUserRequest(
                7505L, "usuario.tres", " ", true, List.of()), "admin", "ip"));
        when(repository.roleExists(99L)).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.createUser(new AdminUserDTO.CreateUserRequest(
                7505L, "usuario.tres", "Demo2026*", true, List.of(99L)), "admin", "ip"));
    }

    @Test
    void updateRolesAndStatusCoverValidationAndNotFoundBranches() {
        assertThrows(BusinessException.class, () -> service.updateStatus(5L, "OTRO", "admin", "ip"));
        when(accounts.findById(5L)).thenReturn(Optional.empty());
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.updateStatus(5L, "ACTIVO", "admin", "ip"));
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.updateRoles(5L, List.of(), "admin", "ip"));
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.resetPassword(5L, "Nueva123*", "admin", "ip"));

        when(accounts.findById(6L)).thenReturn(Optional.of(account(6L, 7102L, "otro.usuario")));
        when(accounts.updateStatus(eq(6L), eq("ACTIVO"), any(java.time.LocalDateTime.class))).thenReturn(0);
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.updateStatus(6L, "ACTIVO", "admin", "ip"));
        when(accounts.updatePassword(eq(6L), anyString(), eq(true))).thenReturn(0);
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.resetPassword(6L, "Nueva123*", "admin", "ip"));

        when(repository.findUsers()).thenReturn(List.of(new AdminUserRepository.UserRow(6L, 7102L,
                "Persona", "ID", null, "otro.usuario", "ACTIVO", false, 0, null, null, List.of())));
        assertEquals("otro.usuario", service.updateRoles(6L, null, "admin", "ip").username());
    }

    @Test
    void createRoleAndListRolesHandleInvalidInputsAndNullAssignments() {
        assertThrows(BusinessException.class, () -> service.createRole(null, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.createRole(
                new AdminUserDTO.CreateRoleRequest("SOPORTE", "x".repeat(256)), "admin", "ip"));
        when(repository.findPermissions()).thenReturn(List.of());
        when(repository.countAssignmentsByRole()).thenReturn(null);
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of())));
        assertEquals(0L, service.listRoles().get(0).assignedPersons());
    }

    @Test
    void updateRolePermissionsRejectsInvalidInputsAndProtectsSuperAdmin() {
        when(repository.roleExists(1L)).thenReturn(true);
        when(repository.findPermissions()).thenReturn(List.of(
                new AdminUserDTO.PermissionView(17L, "ADMIN_PANEL", "Administración", "ACTIVO")));
        when(repository.findRoles()).thenReturn(List.of(
                new AdminUserRepository.RoleRow(1L, "DOCENTE", "Docente", List.of()),
                new AdminUserRepository.RoleRow(6L, "SUPERADMIN", "Superadmin", List.of(17L))));
        assertThrows(BusinessException.class, () -> service.updateRolePermissions(1L, null, "admin", "ip"));
        when(repository.permissionExists(99L)).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.updateRolePermissions(1L, List.of(99L), "admin", "ip"));

        when(repository.roleExists(6L)).thenReturn(true);
        when(repository.permissionExists(17L)).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.updateRolePermissions(6L, List.of(17L), "admin", "ip"));

        var principal = new LocalPrincipal("admin", 7606L, "Administrador", null, List.of("SUPERADMIN"),
                List.of("ADMIN_PANEL"), false);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
        try {
            when(repository.permissionExists(18L)).thenReturn(true);
            assertThrows(BusinessException.class, () -> service.updateRolePermissions(6L, List.of(18L), "admin", "ip"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void nonSuperAdminCannotManageSuperAdminAccounts() {
        var target = new UserAccount(7L, 7103L, "super.otro", "Super Otro", null,
                encoder.encode("Demo123*"), UserAccount.STATUS_ACTIVE, false, 0, null,
                List.of("SUPERADMIN"), List.of("ADMIN_PANEL"));
        when(accounts.findById(7L)).thenReturn(Optional.of(target));
        assertThrows(BusinessException.class, () -> service.updateStatus(7L, "ACTIVO", "admin", "ip"));
    }

}
