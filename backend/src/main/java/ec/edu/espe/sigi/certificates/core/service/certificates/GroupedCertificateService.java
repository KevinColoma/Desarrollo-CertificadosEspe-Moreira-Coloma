/**
 * Archivo: GroupedCertificateService.java. Modulo: certificados.
 * Generacion directa H2 sin solicitud; unicidad por titular y conjunto ordenado.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateSigner;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import ec.edu.espe.sigi.certificates.core.repository.certificates.GroupedCertificateRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.service.administration.SignerService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.GENERATE_OWN_GROUPED_CERTIFICATE;

// Sin @Service: solo se compone explicitamente desde el host sintetico.
public final class GroupedCertificateService {
    @SuppressWarnings("java:S6218") // DTO de respuesta: no se compara por contenido.
    public record Generated(long id, byte[] pdf) {}
    private final GroupedCertificateRepository repository;
    private final ParticipationQueryService portfolio;
    private final PersonIdentityReader people;
    private final SignerService signers;
    private final OwnResourceAccess access;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final CertificatePreviewRenderer renderer;
    private final CertificatePdfGenerator generator;
    private final IntSupplier maxGrouped;

    public GroupedCertificateService(GroupedCertificateRepository repository, ParticipationQueryService portfolio,
            PersonIdentityReader people, SignerService signers, OwnResourceAccess access,
            PlatformTransactionManager manager, Clock clock, CertificatePreviewRenderer renderer,
            CertificatePdfGenerator generator) {
        this(repository, portfolio, people, signers, access, manager, clock, renderer, generator, () -> 50);
    }

    public GroupedCertificateService(GroupedCertificateRepository repository, ParticipationQueryService portfolio,
            PersonIdentityReader people, SignerService signers, OwnResourceAccess access,
            PlatformTransactionManager manager, Clock clock, CertificatePreviewRenderer renderer,
            CertificatePdfGenerator generator, IntSupplier maxGrouped) {
        this.repository = repository;
        this.portfolio = portfolio;
        this.people = people;
        this.signers = signers;
        this.access = access;
        this.transaction = new TransactionTemplate(manager);
        this.clock = clock;
        this.renderer = renderer;
        this.generator = generator;
        this.maxGrouped = maxGrouped;
    }

    public Generated generate(List<Long> selection) {
        long owner = requireOwner(selection);
        var ids = sortedSelection(selection);
        // Revalidar titularidad/permiso tambien en reintentos. Las consultas RO tienen su frontera propia.
        var items = ids.stream().map(portfolio::detail).toList();
        var person = people.findById(owner).orElseThrow(() -> new ResourceNotFoundException("Persona no encontrada."));
        var now = OffsetDateTime.now(clock);
        var department = department(owner);
        var signer = signer(now);
        String key = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        var stored = transaction.execute(status -> {
            // Serializa emisiones del mismo titular; UNIQUE es una defensa adicional ante carreras.
            repository.lockOwner(owner);
            var prior = repository.find(owner, key);
            if (prior.isPresent()) return prior.get();
            long id = repository.insert(owner, key, now);
            String identifier = "CERT-GRUPAL-" + id;
            var document = new GroupedCertificateDocument(identifier,
                    person.firstNames() + " " + person.lastNames(), now, items, department, signer);
            String html = renderer.renderGrouped(document);
            repository.complete(id, owner, identifier, html, ids);
            return new GroupedCertificateRepository.Stored(id, identifier, html);
        });
        // No guardar bytes PDF. Si falla la descarga, repetir regenera el snapshot ya confirmado.
        return new Generated(stored.id(), generator.generateGroupedSnapshot(stored.html()));
    }

    // Vista previa sin persistencia: no crea certificado ni snapshot; si falla la descarga no deja registro.
    public byte[] preview(List<Long> selection) {
        long owner = requireOwner(selection);
        var ids = sortedSelection(selection);
        var items = ids.stream().map(portfolio::detail).toList();
        var person = people.findById(owner).orElseThrow(() -> new ResourceNotFoundException("Persona no encontrada."));
        var now = OffsetDateTime.now(clock);
        var document = new GroupedCertificateDocument("PENDIENTE", person.firstNames() + " " + person.lastNames(),
                now, items, department(owner), signer(now));
        return generator.generateGroupedPreview(renderer.renderGroupedPreview(document));
    }

    private long requireOwner(List<Long> selection) {
        long owner = access.requireOwnerId(GENERATE_OWN_GROUPED_CERTIFICATE);
        int max = Math.max(1, maxGrouped.getAsInt());
        if (selection == null || selection.isEmpty() || selection.size() > max
                || selection.stream().anyMatch(id -> id == null || id < 1 || id > 9_999_999_999L)
                || new HashSet<>(selection).size() != selection.size()) {
            throw new BusinessException("Selecciona entre 1 y " + max + " participaciones distintas y válidas.");
        }
        return owner;
    }

    private static List<Long> sortedSelection(List<Long> selection) {
        return selection.stream().sorted().toList();
    }

    private String department(long owner) {
        return people.findDepartment(owner).orElse(null);
    }

    private CertificateSigner signer(OffsetDateTime issuedAt) {
        return signers.currentActive()
                .map(active -> new CertificateSigner(active.name(), active.position(), issuedAt))
                .orElse(null);
    }
}
