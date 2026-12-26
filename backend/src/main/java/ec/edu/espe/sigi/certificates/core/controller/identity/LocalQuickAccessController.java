/**
 * Archivo: LocalQuickAccessController.java. Modulo: certificados.
 * Acceso rapido solo para desarrollo local: expone las cuentas semilla y su clave inicial del entorno.
 */
package ec.edu.espe.sigi.certificates.core.controller.identity;

import ec.edu.espe.sigi.certificates.core.dto.identity.QuickAccessDTO;
import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@Profile("local")
@ConditionalOnProperty(name = "app.local.quick-access", havingValue = "true")
@RequestMapping(ApiConstants.API_V1 + "/auth")
public class LocalQuickAccessController {

    private static final List<String> DEMO_ACCOUNTS = List.of(
            "carlos.andrade", "lucia.salazar", "andrea.salazar", "diego.cardenas",
            "patricia.cevallos", "sofia.mora");
    private static final Map<String, String> ROLE_LABELS = Map.of(
            "SUPERADMIN", "Administrador",
            "ADMINISTRADOR", "Administrador",
            "DOCENTE", "Docente",
            "ANALISTA", "Analista",
            "DIRECTOR_INVESTIGACION", "Director de Investigación",
            "RECEPCION", "Recepción");

    private final UserAccountRepository accounts;
    private final String adminPassword;
    private final String demoPassword;
    private final boolean seedDemoUsers;

    public LocalQuickAccessController(UserAccountRepository accounts,
                                      @Value("${app.local.bootstrap-admin-password:}") String adminPassword,
                                      @Value("${app.local.demo-password:}") String demoPassword,
                                      @Value("${app.local.seed-demo-users:false}") boolean seedDemoUsers) {
        this.accounts = accounts;
        this.adminPassword = adminPassword;
        this.demoPassword = demoPassword;
        this.seedDemoUsers = seedDemoUsers;
    }

    @GetMapping("/quick-access")
    public ResponseEntity<QuickAccessDTO.Response> quickAccess() {
        List<QuickAccessDTO.Account> result = new ArrayList<>();
        add(result, "admin", adminPassword);
        if (seedDemoUsers) {
            for (String username : DEMO_ACCOUNTS) {
                add(result, username, demoPassword);
            }
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new QuickAccessDTO.Response(true, List.copyOf(result)));
    }

    private void add(List<QuickAccessDTO.Account> result, String username, String password) {
        accounts.findByUsername(username)
                .filter(UserAccount::isActive)
                .ifPresent(account -> {
                    String role = account.roles().isEmpty() ? "" : account.roles().get(0);
                    result.add(new QuickAccessDTO.Account(account.username(), account.displayName(), role,
                            ROLE_LABELS.getOrDefault(role, role),
                            password == null || password.isBlank() ? null : password));
                });
    }
}
