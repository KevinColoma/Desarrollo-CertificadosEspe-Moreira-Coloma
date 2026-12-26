/**
 * Archivo: LocalQuickAccessControllerTest.java. Modulo: certificados.
 * Pruebas unitarias del acceso rapido local: solo cuentas existentes y claves del entorno.
 */
package ec.edu.espe.sigi.certificates.core.controller.identity;

import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocalQuickAccessControllerTest {

    @Mock
    private UserAccountRepository accounts;

    private UserAccount account(String username, String displayName, List<String> roles) {
        return new UserAccount(1L, 7101L, username, displayName, null, "hash",
                UserAccount.STATUS_ACTIVE, true, 0, null, roles, List.of("VIEW_OWN_CONTEXT"));
    }

    @Test
    void listsAdminAndDemoAccountsWithEnvironmentPasswords() {
        lenient().when(accounts.findByUsername("admin"))
                .thenReturn(Optional.of(account("admin", "Administrador del Sistema", List.of("SUPERADMIN"))));
        lenient().when(accounts.findByUsername("carlos.andrade"))
                .thenReturn(Optional.of(account("carlos.andrade", "Carlos Andrade", List.of("DOCENTE"))));
        lenient().when(accounts.findByUsername("patricia.cevallos"))
                .thenReturn(Optional.of(account("patricia.cevallos", "Patricia Cevallos",
                        List.of("DIRECTOR_INVESTIGACION"))));
        var controller = new LocalQuickAccessController(accounts, "AdminInicial1*", "DemoInicial1*", true);

        var response = controller.quickAccess().getBody();

        assertNotNull(response);
        assertTrue(response.enabled());
        var admin = response.accounts().stream().filter(a -> a.username().equals("admin")).findFirst().orElseThrow();
        assertEquals("Administrador", admin.roleLabel());
        assertEquals("AdminInicial1*", admin.password());
        var docente = response.accounts().stream().filter(a -> a.username().equals("carlos.andrade"))
                .findFirst().orElseThrow();
        assertEquals("Docente", docente.roleLabel());
        assertEquals("DemoInicial1*", docente.password());
        var director = response.accounts().stream().filter(a -> a.username().equals("patricia.cevallos"))
                .findFirst().orElseThrow();
        assertEquals("Director de Investigación", director.roleLabel());
    }

    @Test
    void omitsDemoAccountsWhenSeedingIsDisabledAndSkipsMissingUsers() {
        when(accounts.findByUsername("admin"))
                .thenReturn(Optional.of(account("admin", "Administrador del Sistema", List.of("SUPERADMIN"))));
        var controller = new LocalQuickAccessController(accounts, "AdminInicial1*", "DemoInicial1*", false);

        var response = controller.quickAccess().getBody();

        assertNotNull(response);
        assertEquals(1, response.accounts().size());
        assertTrue(response.accounts().stream().noneMatch(a -> a.username().equals("carlos.andrade")));
    }

    @Test
    void leavesPasswordEmptyWhenEnvironmentValueIsMissing() {
        when(accounts.findByUsername("admin"))
                .thenReturn(Optional.of(account("admin", "Administrador del Sistema", List.of("SUPERADMIN"))));
        var controller = new LocalQuickAccessController(accounts, "", "", false);

        var response = controller.quickAccess().getBody();

        assertNotNull(response);
        assertNull(response.accounts().get(0).password());
    }
}
