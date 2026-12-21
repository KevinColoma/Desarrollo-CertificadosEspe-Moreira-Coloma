/**
 * Archivo: ParticipationQueryService.java. Modulo: certificados.
 * Ensambla el listado y detalle autorizados en transacciones de solo lectura.
 */
package ec.edu.espe.sigi.certificates.core.service.research;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.Function;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.RelatedProject;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationPageResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationSummaryResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationReadQueries;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationRows;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_PARTICIPATIONS;

@Service
@Transactional(readOnly = true)
public class ParticipationQueryService {

    private final ParticipationReadQueries repository;
    private final OwnResourceAccess access;

    // Conserva la seleccion Spring Data del host normal; no hay autoseleccion del origen 4C.
    @Autowired
    public ParticipationQueryService(ParticipationQueryRepository repository, OwnResourceAccess access) {
        this((ParticipationReadQueries) repository, access);
    }

    public ParticipationQueryService(ParticipationReadQueries repository, OwnResourceAccess access) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.access = Objects.requireNonNull(access, "access");
    }

    public ParticipationPageResponseDTO list(ParticipationSearch search) {
        long ownerId = access.requireOwnerId(VIEW_OWN_PARTICIPATIONS);
        var rows = repository.findPage(ownerId, search);
        long total = repository.count(ownerId, search);
        long totalPages = total / search.size() + (total % search.size() == 0 ? 0 : 1);

        Map<Long, List<String>> functions = rows.isEmpty() ? Map.of() : repository
                .findFunctions(ownerId, rows.stream().map(ParticipationRows.Summary::id).toList())
                .stream()
                .collect(Collectors.groupingBy(ParticipationRows.Function::participationId,
                        Collectors.mapping(ParticipationRows.Function::name, Collectors.toUnmodifiableList())));

        var items = rows.stream().map(row -> new ParticipationSummaryResponseDTO(
                row.id(), row.category(), row.name(), row.status(), row.startDate(), row.endDate(),
                row.directProjectStatus(), functions.getOrDefault(row.id(), List.of()))).toList();
        return new ParticipationPageResponseDTO(items, search.page(), search.size(), total, totalPages);
    }

    public ParticipationDetailResponseDTO detail(long participationId) {
        long ownerId = access.requireOwnerId(VIEW_OWN_PARTICIPATIONS);
        var detail = repository.findDetail(ownerId, participationId)
                .orElseThrow(() -> new ResourceNotFoundException("Participación no encontrada."));
        var row = detail.summary();
        var functions = repository.findFunctions(ownerId, List.of(participationId)).stream()
                .map(function -> new Function(function.name(), function.description())).toList();
        List<RelatedProject> projects = detail.activity() == null
                ? List.of() : repository.findRelatedProjects(ownerId, participationId);
        return new ParticipationDetailResponseDTO(row.id(), row.category(), row.name(), row.status(),
                row.startDate(), row.endDate(), detail.observation(), functions, detail.directProject(),
                detail.activity(), projects);
    }
}
