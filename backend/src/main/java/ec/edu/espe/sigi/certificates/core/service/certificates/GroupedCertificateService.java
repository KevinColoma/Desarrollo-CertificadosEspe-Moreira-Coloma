/**
 * Archivo: GroupedCertificateService.java. Modulo: certificados.
 * Generacion directa H2 sin solicitud; unicidad por titular y conjunto ordenado.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import ec.edu.espe.sigi.certificates.core.repository.certificates.GroupedCertificateRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.GENERATE_OWN_GROUPED_CERTIFICATE;

// Sin @Service: solo se compone explicitamente desde el host sintetico.
public final class GroupedCertificateService {
    public record Generated(long id, byte[] pdf) {}
    private final GroupedCertificateRepository repository;
    private final ParticipationQueryService portfolio;
    private final PersonIdentityReader people;
    private final OwnResourceAccess access;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final CertificatePreviewRenderer renderer;
    private final CertificatePdfGenerator generator;

    public GroupedCertificateService(GroupedCertificateRepository repository, ParticipationQueryService portfolio,
            PersonIdentityReader people, OwnResourceAccess access, PlatformTransactionManager manager, Clock clock,
            CertificatePreviewRenderer renderer, CertificatePdfGenerator generator) {
        this.repository = repository;
        this.portfolio = portfolio;
        this.people = people;
        this.access = access;
        this.transaction = new TransactionTemplate(manager);
        this.clock = clock;
        this.renderer = renderer;
        this.generator = generator;
    }

    public Generated generate(List<Long> selection) {
        long owner = access.requireOwnerId(GENERATE_OWN_GROUPED_CERTIFICATE);
        if (selection == null || selection.isEmpty() || selection.size() > 50
                || selection.stream().anyMatch(id -> id == null || id < 1 || id > 9_999_999_999L)
                || new HashSet<>(selection).size() != selection.size()) {
            throw new BusinessException("Selecciona entre 1 y 50 participaciones distintas y válidas.");
        }
        var ids = selection.stream().sorted().toList();
        // Revalidar titularidad/permiso tambien en reintentos. Las consultas RO tienen su frontera propia.
        var items = ids.stream().map(portfolio::detail).toList();
        var person = people.findById(owner).orElseThrow(() -> new ResourceNotFoundException("Persona no encontrada."));
        String key = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        var stored = transaction.execute(status -> {
            // Serializa emisiones del mismo titular; UNIQUE es una defensa adicional ante carreras.
            repository.lockOwner(owner);
            var prior = repository.find(owner, key);
            if (prior.isPresent()) return prior.get();
            var now = OffsetDateTime.now(clock);
            long id = repository.insert(owner, key, now);
            String identifier = "SYNTHETIC-GROUP-" + id;
            var document = new GroupedCertificateDocument(identifier,
                    person.firstNames() + " " + person.lastNames(), now, items);
            String html = renderer.renderGrouped(document);
            repository.complete(id, owner, identifier, html, ids);
            return new GroupedCertificateRepository.Stored(id, identifier, html);
        });
        // No guardar bytes PDF. Si falla la descarga, repetir regenera el snapshot ya confirmado.
        return new Generated(stored.id(), generator.generateGroupedSnapshot(stored.html()));
    }
}
