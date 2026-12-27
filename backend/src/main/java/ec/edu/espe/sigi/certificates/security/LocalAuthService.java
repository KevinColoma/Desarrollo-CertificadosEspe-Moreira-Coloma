/**
 * Archivo: LocalAuthService.java. Modulo: certificados.
 * Autentica credenciales locales con BCrypt, bloqueo por intentos y cambio obligatorio de clave.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import ec.edu.espe.sigi.certificates.core.service.admin.AuditService;
import ec.edu.espe.sigi.certificates.core.service.admin.ParameterService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Optional;

@Service
public class LocalAuthService {
    private static final String USER_ENTITY = "USUARIO";

    public static final String SESSION_ATTRIBUTE = "SIGI_AUTH_USERNAME";
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final int MAX_PASSWORD_LENGTH = 100;

    private final UserAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final ParameterService parameters;
    private final AuditService audit;
    private final Clock clock;
    private final int defaultMaxAttempts;
    private final int defaultLockMinutes;
    private final int defaultMinLength;
    private final String dummyHash;

    public LocalAuthService(UserAccountRepository accounts, PasswordEncoder passwordEncoder,
                            ParameterService parameters, AuditService audit, Clock clock,
                            @Value("${app.local.max-failed-attempts:5}") int defaultMaxAttempts,
                            @Value("${app.local.lock-minutes:15}") int defaultLockMinutes,
                            @Value("${app.security.password-min-length:8}") int defaultMinLength) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.parameters = parameters;
        this.audit = audit;
        this.clock = clock;
        this.defaultMaxAttempts = defaultMaxAttempts;
        this.defaultLockMinutes = defaultLockMinutes;
        this.defaultMinLength = defaultMinLength;
        // Coste equivalente para usuarios inexistentes y evitar enumeracion por tiempo.
        this.dummyHash = passwordEncoder.encode("local-dummy-password-not-used");
    }

    public LocalPrincipal authenticate(String rawUsername, String password, String ip) {
        String username = normalize(rawUsername);
        if (username.isEmpty() || password == null || password.isBlank()) {
            throw new AuthFailureException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos.");
        }
        var account = accounts.findByUsername(username).orElse(null);
        if (account == null) {
            passwordEncoder.matches(password, dummyHash);
            audit.writeEvent(username, null, "LOGIN_FALLIDO", USER_ENTITY, null, "Usuario inexistente", ip);
            throw new AuthFailureException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos.");
        }
        LocalDateTime now = now();
        if (!account.isActive()) {
            audit.writeEvent(username, account.idPersona(), "LOGIN_DENEGADO", USER_ENTITY,
                    Long.toString(account.idUsuario()), "Cuenta no activa: " + account.status(), ip);
            throw new AuthFailureException(HttpStatus.FORBIDDEN, "La cuenta está inactiva. Contacta al administrador.");
        }
        if (account.isLocked(now)) {
            long minutes = Math.max(1, Duration.between(now.atZone(ZONE), account.lockedUntil().atZone(ZONE)).toMinutes() + 1);
            audit.writeEvent(username, account.idPersona(), "LOGIN_BLOQUEADO", USER_ENTITY,
                    Long.toString(account.idUsuario()), "Cuenta bloqueada temporalmente", ip);
            throw new AuthFailureException(HttpStatus.LOCKED,
                    "La cuenta está bloqueada temporalmente. Intenta de nuevo en " + minutes + " minuto(s).");
        }
        int previousAttempts = account.lockedUntil() != null ? 0 : account.failedAttempts();
        if (!passwordEncoder.matches(password, account.passwordHash())) {
            int attempts = previousAttempts + 1;
            int maxAttempts = maxAttempts();
            LocalDateTime lockedUntil = null;
            if (attempts >= maxAttempts) {
                lockedUntil = now.plusMinutes(lockMinutes());
                accounts.updateLoginFailure(account.idUsuario(), attempts, lockedUntil);
                audit.writeEvent(username, account.idPersona(), "LOGIN_BLOQUEADO", USER_ENTITY,
                        Long.toString(account.idUsuario()), "Máximo de intentos fallidos alcanzado", ip);
                throw new AuthFailureException(HttpStatus.LOCKED,
                        "Se alcanzó el máximo de intentos fallidos. La cuenta se bloqueó por "
                                + lockMinutes() + " minuto(s).");
            }
            accounts.updateLoginFailure(account.idUsuario(), attempts, lockedUntil);
            audit.writeEvent(username, account.idPersona(), "LOGIN_FALLIDO", USER_ENTITY,
                    Long.toString(account.idUsuario()), "Contraseña incorrecta (intento " + attempts + ")", ip);
            throw new AuthFailureException(HttpStatus.UNAUTHORIZED,
                    "Usuario o contraseña incorrectos. Intentos restantes: " + (maxAttempts - attempts) + ".");
        }
        accounts.updateLoginSuccess(account.idUsuario(), now);
        audit.writeEvent(username, account.idPersona(), "LOGIN_OK", USER_ENTITY,
                Long.toString(account.idUsuario()), "Inicio de sesión local", ip);
        return toPrincipal(account);
    }

    /** Relee la cuenta vigente en cada peticion para reflejar cambios de permisos o estado. */
    public Optional<LocalPrincipal> findPrincipal(String rawUsername) {
        if (rawUsername == null || rawUsername.isBlank()) {
            return Optional.empty();
        }
        return accounts.findByUsername(normalize(rawUsername))
                .filter(UserAccount::isActive)
                .filter(account -> !account.isLocked(now()))
                .map(this::toPrincipal);
    }

    public void changePassword(String rawUsername, String currentPassword, String newPassword, String ip) {
        String username = normalize(rawUsername);
        var account = accounts.findByUsername(username)
                .orElseThrow(() -> new AuthFailureException(HttpStatus.UNAUTHORIZED, "Sesión no válida."));
        LocalDateTime now = now();
        if (!account.isActive()) {
            throw new AuthFailureException(HttpStatus.FORBIDDEN, "La cuenta está inactiva. Contacta al administrador.");
        }
        if (account.isLocked(now)) {
            throw new AuthFailureException(HttpStatus.LOCKED,
                    "La cuenta está bloqueada temporalmente. Intenta de nuevo más tarde.");
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, account.passwordHash())) {
            audit.writeEvent(username, account.idPersona(), "CAMBIO_CLAVE_FALLIDO", USER_ENTITY,
                    Long.toString(account.idUsuario()), "Contraseña actual incorrecta", ip);
            throw new BusinessException("La contraseña actual no es correcta.");
        }
        validateNewPassword(newPassword, account.username());
        if (passwordEncoder.matches(newPassword, account.passwordHash())) {
            throw new BusinessException("La nueva contraseña debe ser diferente de la actual.");
        }
        accounts.updatePassword(account.idUsuario(), passwordEncoder.encode(newPassword), false);
        audit.writeEvent(username, account.idPersona(), "CLAVE_ACTUALIZADA", USER_ENTITY,
                Long.toString(account.idUsuario()), "Cambio de contraseña local", ip);
    }

    public void validateNewPassword(String password, String username) {
        int minLength = parameters.intValue("SEGURIDAD_LONGITUD_MINIMA_CLAVE", defaultMinLength);
        if (password == null || password.length() < minLength || password.length() > MAX_PASSWORD_LENGTH) {
            throw new BusinessException("La contraseña debe tener entre " + minLength + " y "
                    + MAX_PASSWORD_LENGTH + " caracteres.");
        }
        if (password.chars().anyMatch(Character::isWhitespace)
                || password.chars().noneMatch(Character::isLetter)
                || password.chars().noneMatch(Character::isDigit)) {
            throw new BusinessException("La contraseña debe incluir al menos una letra y un número, sin espacios.");
        }
        if (username != null && password.toLowerCase(Locale.ROOT).contains(username.toLowerCase(Locale.ROOT))) {
            throw new BusinessException("La contraseña no puede contener el nombre de usuario.");
        }
    }

    public LocalPrincipal toPrincipal(UserAccount account) {
        return new LocalPrincipal(account.username(), account.idPersona(), account.displayName(),
                account.email(), account.roles(), account.permissions(), account.mustChangePassword());
    }

    private int maxAttempts() {
        return Math.max(1, parameters.intValue("SEGURIDAD_MAX_INTENTOS", defaultMaxAttempts));
    }

    private int lockMinutes() {
        return Math.max(1, parameters.intValue("SEGURIDAD_BLOQUEO_MINUTOS", defaultLockMinutes));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock.withZone(ZONE));
    }

    private static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
