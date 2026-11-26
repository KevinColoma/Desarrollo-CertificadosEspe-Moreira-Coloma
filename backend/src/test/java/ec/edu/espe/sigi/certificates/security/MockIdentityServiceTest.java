/**
 * Archivo: MockIdentityServiceTest.java. Modulo: certificados.
 * Verifica la resolucion de identidades solo por alias autorizados.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MockIdentityServiceTest {

    private final IdentityQueryService identities = mock(IdentityQueryService.class);
    private final MockIdentityService service =
            new MockIdentityService(new MockIdentityCatalog(Map.of("fixture", 100L)), identities);

    @Test
    void shouldNotQueryByUnknownAliasOrDirectIdentifier() {
        assertThat(service.resolve("outside")).isEmpty();
        assertThat(service.resolve("100")).isEmpty();
        verifyNoInteractions(identities);
    }

    @Test
    void shouldRequireAnExistingPersonForAnAllowedAlias() {
        when(identities.findById(100L)).thenReturn(Optional.empty());
        assertThat(service.resolve("fixture")).isEmpty();
    }

    @Test
    void shouldReturnOnlyTheRegisteredIdentityAndRoles() {
        when(identities.findById(100L)).thenReturn(Optional.of(
                new PersonIdentityDTO(100L, "Persona", "Ficticia", List.of("SOLICITANTE", "OTRO"))));

        assertThat(service.resolve("fixture")).contains(
                new MockPrincipal("fixture", 100L, "Persona Ficticia", List.of("SOLICITANTE", "OTRO")));
    }
}
