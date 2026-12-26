/**
 * Archivo: LocalSecuritySeeder.java. Modulo: certificados.
 * Completa al arranque local la imagen del firmante sembrado y las cuentas demo con BCrypt.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

@Component
@Profile("local")
public class LocalSecuritySeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalSecuritySeeder.class);
    private static final String SIGNATURE_ASSET = "certificates/preview/assets/firma-director-demo.png";
    private static final long PLACEHOLDER_MAX_BYTES = 100;

    private final SignerRepository signers;
    private final UserAccountRepository accounts;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final LocalAuthService authService;
    private final boolean seedDemoUsers;
    private final String bootstrapAdminPassword;
    private final String demoPassword;

    public LocalSecuritySeeder(SignerRepository signers, UserAccountRepository accounts, JdbcTemplate jdbc,
                               PasswordEncoder passwordEncoder, LocalAuthService authService,
                               @Value("${app.local.seed-demo-users:false}") boolean seedDemoUsers,
                               @Value("${app.local.bootstrap-admin-password:}") String bootstrapAdminPassword,
                               @Value("${app.local.demo-password:}") String demoPassword) {
        this.signers = signers;
        this.accounts = accounts;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.seedDemoUsers = seedDemoUsers;
        this.bootstrapAdminPassword = bootstrapAdminPassword;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSignerImage();
        ensureAdminAccount();
        if (seedDemoUsers) {
            ensureDemoAccounts();
        }
    }

    private void ensureSignerImage() {
        var active = signers.findActive();
        if (active.isEmpty()) {
            log.warn("No active signer configured; certificates cannot be issued until an administrator registers one.");
            return;
        }
        byte[] current = active.get().image();
        if (current != null && current.length > PLACEHOLDER_MAX_BYTES) {
            return;
        }
        try (var stream = new ClassPathResource(SIGNATURE_ASSET).getInputStream()) {
            byte[] image = stream.readAllBytes();
            signers.updateActiveImage(image);
            log.info("Active signer signature image loaded from classpath asset ({} bytes).", image.length);
        } catch (IOException failure) {
            log.warn("Signature asset could not be loaded; placeholder image remains.", failure);
        }
    }

    private void ensureAdminAccount() {
        if (accounts.usernameExists("admin", null)) {
            return;
        }
        if (bootstrapAdminPassword == null || bootstrapAdminPassword.isBlank()) {
            throw new IllegalStateException(
                    "Define APP_LOCAL_BOOTSTRAP_ADMIN_PASSWORD en el entorno local para crear la cuenta admin inicial.");
        }
        ensureAccount("admin", "ADMIN-SISTEMA", List.of("SUPERADMIN"), bootstrapAdminPassword, true);
    }

    private void ensureDemoAccounts() {
        if (demoPassword == null || demoPassword.isBlank()) {
            throw new IllegalStateException(
                    "APP_LOCAL_SEED_DEMO_USERS=true requiere APP_LOCAL_DEMO_PASSWORD en el entorno local.");
        }
        // Las cuentas de demostracion nacen con cambio obligatorio de clave en el primer acceso.
        ensureAccount("carlos.andrade", "SYNTHETIC-6A", List.of(), demoPassword, true);
        ensureAccount("lucia.salazar", "SYNTHETIC-6B", List.of(), demoPassword, true);
        ensureAccount("andrea.salazar", "SYNTHETIC-ADM-3", List.of(), demoPassword, true);
        ensureAccount("diego.cardenas", "SYNTHETIC-ADM-4", List.of(), demoPassword, true);
        ensureAccount("patricia.cevallos", "SYNTHETIC-ADM-2", List.of(), demoPassword, true);
        ensureAccount("sofia.mora", "SYNTHETIC-ADM-1", List.of(), demoPassword, true);
    }

    private void ensureAccount(String username, String identification, List<String> roleNames,
                               String rawPassword, boolean mustChangePassword) {
        if (accounts.usernameExists(username, null)) {
            return;
        }
        var personIds = jdbc.queryForList("SELECT id_persona FROM CERTIFICADOS.PERSONA WHERE cedula = ?",
                Long.class, identification);
        if (personIds.isEmpty()) {
            log.warn("Seed person for username {} was not found (identification {}).", username, identification);
            return;
        }
        long personId = personIds.get(0);
        if (!ensurePasswordPolicy(rawPassword, username)) {
            return;
        }
        accounts.create(new UserAccountRepository.CreateUser(personId, username,
                passwordEncoder.encode(rawPassword), UserAccount.STATUS_ACTIVE, mustChangePassword));
        for (String roleName : roleNames) {
            jdbc.update("""
                    INSERT INTO CERTIFICADOS.PERSONA_ROL (id_persona, id_rol)
                    SELECT ?, id_rol FROM CERTIFICADOS.ROL WHERE nombre = ?
                      AND NOT EXISTS (SELECT 1 FROM CERTIFICADOS.PERSONA_ROL pr
                                      WHERE pr.id_persona = ? AND pr.id_rol = CERTIFICADOS.ROL.id_rol)
                    """, personId, roleName, personId);
        }
        log.info("Local account seeded: {} (change required: {}).", username, mustChangePassword);
    }

    private boolean ensurePasswordPolicy(String password, String username) {
        try {
            authService.validateNewPassword(password, username);
            return true;
        } catch (BusinessException invalid) {
            throw new IllegalStateException("La contraseña inicial configurada para " + username
                    + " no cumple la política: " + invalid.getMessage(), invalid);
        }
    }
}
