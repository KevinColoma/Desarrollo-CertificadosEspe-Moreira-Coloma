/**
 * Archivo: MockIdentityService.java. Modulo: certificados.
 * Resuelve alias permitidos en Oracle sin aceptar autoridades del cliente.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@Profile("mock")
@RequiredArgsConstructor
public class MockIdentityService {

    static final String SESSION_ATTRIBUTE = MockIdentityService.class.getName() + ".selection";

    record Selection(String alias, long personId) {
    }

    private final MockIdentityCatalog catalog;
    private final IdentityQueryService identities;

    public Optional<MockPrincipal> resolve(String alias) {
        return Optional.ofNullable(catalog.aliases().get(alias))
                .flatMap(identities::findById)
                .map(person -> new MockPrincipal(alias, person.personId(),
                        (person.firstNames() + " " + person.lastNames()).strip(), person.roles()));
    }
}
