/**
 * Archivo: UserAccountRepository.java. Modulo: certificados.
 * Puerto de persistencia de cuentas locales (USUARIO) y su contexto RBAC.
 */
package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserAccountRepository {

    record CreateUser(long personId, String username, String passwordHash, String status, boolean mustChangePassword) {
    }

    Optional<UserAccount> findByUsername(String username);

    Optional<UserAccount> findById(long idUsuario);

    List<UserAccount> findAll();

    boolean usernameExists(String username, Long excludeUserId);

    long create(CreateUser create);

    int updatePassword(long idUsuario, String passwordHash, boolean mustChangePassword);

    int updateStatus(long idUsuario, String status, LocalDateTime now);

    int updateLoginSuccess(long idUsuario, LocalDateTime now);

    int updateLoginFailure(long idUsuario, int failedAttempts, LocalDateTime lockedUntil);

    int resetLoginState(long idUsuario);
}
