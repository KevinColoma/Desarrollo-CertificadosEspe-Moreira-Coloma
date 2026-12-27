/**
 * Archivo: AdminUserService.java. Modulo: certificados.
 * Reglas de administracion de usuarios locales, roles y permisos del panel.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminUserDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import ec.edu.espe.sigi.certificates.core.repository.admin.AdminUserRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import ec.edu.espe.sigi.certificates.security.LocalAuthService;
import ec.edu.espe.sigi.certificates.security.SecurityUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class AdminUserService {

    private static final String USERNAME_PATTERN = "[a-z0-9._-]{3,60}";
    private static final String TEMP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final String USER_ENTITY = "USUARIO";
    private static final String SUPERADMIN_ROLE = "SUPERADMIN";
    private static final String ROLE_NOT_FOUND = "Rol no encontrado.";

    private final UserAccountRepository accounts;
    private final AdminUserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final LocalAuthService authService;
    private final AuditService audit;
    private final Clock clock;
    private final ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications;
    private final SecureRandom random = new SecureRandom();

    public AdminUserService(UserAccountRepository accounts, AdminUserRepository repository,
                            PasswordEncoder passwordEncoder, LocalAuthService authService,
                            AuditService audit, Clock clock) {
        this(accounts, repository, passwordEncoder, authService, audit, clock, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AdminUserService(UserAccountRepository accounts, AdminUserRepository repository,
                            PasswordEncoder passwordEncoder, LocalAuthService authService,
                            AuditService audit, Clock clock,
                            ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications) {
        this.accounts = accounts;
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.audit = audit;
        this.clock = clock;
        this.notifications = notifications == null
                ? ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort.NO_OP : notifications;
    }

    public List<AdminUserDTO.UserView> listUsers() {
        return repository.findUsers().stream().map(AdminUserService::toView).toList();
    }

    public List<AdminUserDTO.AvailablePerson> availablePersons(String query) {
        return repository.findAvailablePersons(query);
    }

    @Transactional
    public AdminUserDTO.UserView createUser(AdminUserDTO.CreateUserRequest request, String actor, String ip) {
        if (request == null || request.personId() == null) {
            throw new BusinessException("Selecciona la persona a la que se asignará la cuenta.");
        }
        String username = normalizeUsername(request.username());
        if (!username.matches(USERNAME_PATTERN)) {
            throw new BusinessException("El usuario debe tener entre 3 y 60 caracteres: letras minúsculas, números, punto, guion o guion bajo.");
        }
        if (!repository.personExists(request.personId())) {
            throw new ResourceNotFoundException("La persona seleccionada no existe.");
        }
        if (repository.personAlreadyHasUser(request.personId())) {
            throw new BusinessException("La persona seleccionada ya tiene una cuenta de acceso.");
        }
        if (accounts.usernameExists(username, null)) {
            throw new BusinessException("El nombre de usuario ya está en uso.");
        }
        if (request.password() == null || request.password().isBlank()) {
            throw new BusinessException("Indica una contraseña inicial para la cuenta.");
        }
        authService.validateNewPassword(request.password(), username);
        List<Long> roleIds = validateRoleIds(request.roleIds());
        if (!isActorSuperAdmin() && roleIds.stream().anyMatch(this::isSuperAdminRole)) {
            throw new BusinessException("Solo un SUPERADMIN puede asignar el rol SUPERADMIN.");
        }
        boolean mustChange = request.mustChangePassword() == null || request.mustChangePassword();
        long id = accounts.create(new UserAccountRepository.CreateUser(request.personId(), username,
                passwordEncoder.encode(request.password()), UserAccount.STATUS_ACTIVE, mustChange));
        if (!roleIds.isEmpty()) {
            repository.replacePersonRoles(request.personId(), roleIds);
        }
        audit.writeEvent(actor, null, "USUARIO_CREADO", USER_ENTITY, Long.toString(id),
                "Cuenta " + username + " creada para persona " + request.personId(), ip);
        notifications.accountCreated(request.personId(), username);
        return findUserView(id);
    }

    @Transactional
    public AdminUserDTO.UserView updateRoles(long userId, List<Long> roleIds, String actor, String ip) {
        var account = requireAccount(userId);
        requireCanManage(account);
        List<Long> ids = validateRoleIds(roleIds);
        if (!isActorSuperAdmin() && ids.stream().anyMatch(this::isSuperAdminRole)) {
            throw new BusinessException("Solo un SUPERADMIN puede asignar el rol SUPERADMIN.");
        }
        if (account.username().equals(actor) && !roleIdsIncludeAdminPanel(ids)) {
            throw new BusinessException("No puedes quitarte a ti mismo el acceso de administración.");
        }
        repository.replacePersonRoles(account.idPersona(), ids);
        audit.writeEvent(actor, null, "USUARIO_ROLES_ACTUALIZADOS", USER_ENTITY, Long.toString(userId),
                "Roles asignados: " + ids, ip);
        notifications.accountRolesUpdated(account.idPersona(), account.username());
        return findUserView(userId);
    }

    @Transactional
    public AdminUserDTO.UserView updateStatus(long userId, String rawStatus, String actor, String ip) {
        String status = rawStatus == null ? "" : rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!Set.of(UserAccount.STATUS_ACTIVE, UserAccount.STATUS_INACTIVE, UserAccount.STATUS_BLOCKED)
                .contains(status)) {
            throw new BusinessException("Estado de usuario no válido.");
        }
        var account = requireAccount(userId);
        requireCanManage(account);
        if (account.username().equals(actor) && !UserAccount.STATUS_ACTIVE.equals(status)) {
            throw new BusinessException("No puedes desactivar tu propia cuenta.");
        }
        if (accounts.updateStatus(userId, status, now()) != 1) {
            throw new ResourceNotFoundException("Usuario no encontrado.");
        }
        audit.writeEvent(actor, null, "USUARIO_ESTADO_ACTUALIZADO", USER_ENTITY, Long.toString(userId),
                "Estado " + status, ip);
        notifications.accountStatusUpdated(account.idPersona(), account.username(), status);
        return findUserView(userId);
    }

    @Transactional
    public AdminUserDTO.ResetPasswordResult resetPassword(long userId, String newPassword, String actor, String ip) {
        var account = requireAccount(userId);
        requireCanManage(account);
        String password = newPassword;
        String temporary = null;
        if (password == null || password.isBlank()) {
            temporary = generateTemporaryPassword();
            password = temporary;
        }
        authService.validateNewPassword(password, account.username());
        if (accounts.updatePassword(userId, passwordEncoder.encode(password), true) != 1) {
            throw new ResourceNotFoundException("Usuario no encontrado.");
        }
        audit.writeEvent(actor, null, "USUARIO_CLAVE_RESTABLECIDA", USER_ENTITY, Long.toString(userId),
                "Contraseña restablecida con cambio obligatorio", ip);
        notifications.accountPasswordReset(account.idPersona(), account.username());
        return new AdminUserDTO.ResetPasswordResult(account.username(), temporary);
    }

    public List<AdminUserDTO.PermissionView> listPermissions() {
        return repository.findPermissions();
    }

    @Transactional
    public AdminUserDTO.RoleView createRole(AdminUserDTO.CreateRoleRequest request, String actor, String ip) {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new BusinessException("Indica el nombre del rol.");
        }
        String name = request.name().trim().toUpperCase(Locale.ROOT);
        if (!name.matches("[A-Z_]{3,50}")) {
            throw new BusinessException("El nombre del rol debe usar mayúsculas y guion bajo (3 a 50 caracteres).");
        }
        String description = request.description() == null ? null : request.description().trim();
        if (description != null && description.length() > 255) {
            throw new BusinessException("La descripción del rol admite hasta 255 caracteres.");
        }
        if (repository.roleNameExists(name)) {
            throw new BusinessException("Ya existe un rol con ese nombre.");
        }
        long id = repository.createRole(name, description == null || description.isBlank() ? null : description);
        audit.writeEvent(actor, null, "ROL_CREADO", "ROL", Long.toString(id), "Rol " + name + " creado", ip);
        return listRoles().stream().filter(role -> role.id() == id).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(ROLE_NOT_FOUND));
    }

    public List<AdminUserDTO.RoleView> listRoles() {
        var permissions = repository.findPermissions().stream()
                .collect(java.util.stream.Collectors.toMap(AdminUserDTO.PermissionView::id, p -> p));
        var assignments = repository.countAssignmentsByRole();
        if (assignments == null) {
            assignments = java.util.Map.of();
        }
        var counts = assignments;
        return repository.findRoles().stream().map(role -> new AdminUserDTO.RoleView(role.id(), role.name(),
                role.description(), role.permissionIds().stream()
                .filter(permissions::containsKey).map(permissions::get).toList(),
                counts.getOrDefault(role.id(), 0L))).toList();
    }

    @Transactional
    public void deleteRole(long roleId, String actor, String ip) {
        var role = repository.findRoles().stream().filter(item -> item.id() == roleId).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(ROLE_NOT_FOUND));
        if (SUPERADMIN_ROLE.equals(role.name())) {
            throw new BusinessException("El rol SUPERADMIN no se puede eliminar.");
        }
        long assigned = repository.countRoleAssignments(roleId);
        if (assigned > 0) {
            throw new BusinessException("No se puede eliminar el rol " + role.name() + ": tiene "
                    + assigned + " persona(s) o usuario(s) asignados.");
        }
        if (repository.deleteRole(roleId) != 1) {
            if (repository.countRoleAssignments(roleId) > 0) {
                throw new BusinessException("El rol " + role.name()
                        + " tiene personas asignadas y no se puede eliminar.");
            }
            throw new ResourceNotFoundException(ROLE_NOT_FOUND);
        }
        audit.writeEvent(actor, null, "ROL_ELIMINADO", "ROL", Long.toString(roleId),
                "Rol " + role.name() + " eliminado", ip);
    }

    @Transactional
    public AdminUserDTO.RoleView updateRolePermissions(long roleId, List<Long> permissionIds,
                                                       String actor, String ip) {
        if (!repository.roleExists(roleId)) {
            throw new ResourceNotFoundException(ROLE_NOT_FOUND);
        }
        if (permissionIds == null) {
            throw new BusinessException("Indica la lista de permisos del rol.");
        }
        var ids = new LinkedHashSet<>(permissionIds);
        for (Long id : ids) {
            if (id == null || !repository.permissionExists(id)) {
                throw new BusinessException("Uno de los permisos seleccionados no existe.");
            }
        }
        var adminPermission = repository.findPermissions().stream()
                .filter(p -> "ADMIN_PANEL".equals(p.code())).findFirst()
                .orElseThrow(() -> new IllegalStateException("Permiso ADMIN_PANEL no configurado."));
        boolean superAdmin = repository.findRoles().stream()
                .anyMatch(role -> role.id() == roleId && SUPERADMIN_ROLE.equals(role.name()));
        if (superAdmin && !isActorSuperAdmin()) {
            throw new BusinessException("Solo un SUPERADMIN puede modificar los permisos del rol SUPERADMIN.");
        }
        if (superAdmin && !ids.contains(adminPermission.id())) {
            throw new BusinessException("El rol SUPERADMIN debe conservar el permiso ADMIN_PANEL.");
        }
        repository.replaceRolePermissions(roleId, List.copyOf(ids));
        audit.writeEvent(actor, null, "ROL_PERMISOS_ACTUALIZADOS", "ROL", Long.toString(roleId),
                "Permisos asignados: " + ids, ip);
        return listRoles().stream().filter(role -> role.id() == roleId).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(ROLE_NOT_FOUND));
    }

    private void requireCanManage(UserAccount account) {
        if (account.roles().contains(SUPERADMIN_ROLE) && !isActorSuperAdmin()) {
            throw new BusinessException("Solo un SUPERADMIN puede administrar cuentas SUPERADMIN.");
        }
    }

    private boolean isSuperAdminRole(long roleId) {
        return repository.findRoles().stream()
                .anyMatch(role -> role.id() == roleId && SUPERADMIN_ROLE.equals(role.name()));
    }

    private static boolean isActorSuperAdmin() {
        return SecurityUtils.localPrincipal()
                .map(principal -> principal.roles().contains(SUPERADMIN_ROLE))
                .orElse(false);
    }

    private boolean roleIdsIncludeAdminPanel(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return false;
        }
        long adminPanelId = repository.findPermissions().stream()
                .filter(p -> "ADMIN_PANEL".equals(p.code())).mapToLong(AdminUserDTO.PermissionView::id)
                .findFirst().orElse(-1);
        return repository.findRoles().stream()
                .anyMatch(role -> roleIds.contains(role.id()) && role.permissionIds().contains(adminPanelId));
    }

    private List<Long> validateRoleIds(List<Long> roleIds) {
        if (roleIds == null) {
            return List.of();
        }
        var distinct = new LinkedHashSet<Long>();
        for (Long id : roleIds) {
            if (id == null || !repository.roleExists(id)) {
                throw new BusinessException("Uno de los roles seleccionados no existe.");
            }
            distinct.add(id);
        }
        return List.copyOf(distinct);
    }

    private UserAccount requireAccount(long userId) {
        return accounts.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }

    private AdminUserDTO.UserView findUserView(long userId) {
        return repository.findUsers().stream().filter(user -> user.id() == userId).findFirst()
                .map(AdminUserService::toView)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }

    private static AdminUserDTO.UserView toView(AdminUserRepository.UserRow row) {
        return new AdminUserDTO.UserView(row.id(), row.personId(), row.personName(), row.identification(),
                row.email(), row.username(), row.status(), row.mustChangePassword(), row.failedAttempts(),
                row.lockedUntil(), row.lastAccess(), row.roles());
    }

    private String generateTemporaryPassword() {
        StringBuilder builder = new StringBuilder();
        builder.append((char) ('A' + random.nextInt(26)));
        for (int i = 0; i < 10; i++) {
            builder.append(TEMP_ALPHABET.charAt(random.nextInt(TEMP_ALPHABET.length())));
        }
        builder.append((char) ('0' + random.nextInt(10)));
        return builder.toString();
    }

    private static String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock.withZone(ZONE));
    }
}
