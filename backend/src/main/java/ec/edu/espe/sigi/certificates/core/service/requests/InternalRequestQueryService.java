/**
 * Archivo: InternalRequestQueryService.java. Modulo: certificados.
 * Autoriza y prepara las consultas de seguimiento interno en solo lectura.
 */
package ec.edu.espe.sigi.certificates.core.service.requests;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestPageResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class InternalRequestQueryService {

    private final InternalRequestQueryRepository repository;
    private final OwnResourceAccess access;
    private final InternalRequestMapper mapper;

    public InternalRequestPageResponseDTO list(InternalRequestSearch search) {
        long ownerId = access.requireOwnerId(VIEW_OWN_INTERNAL_REQUESTS);
        var items = repository.findPage(ownerId, search).stream().map(this::toResponse).toList();
        long total = repository.count(ownerId, search);
        long totalPages = total / search.size() + (total % search.size() == 0 ? 0 : 1);
        return new InternalRequestPageResponseDTO(items, search.page(), search.size(), total, totalPages);
    }

    public InternalRequestResponseDTO detail(long requestId) {
        long ownerId = access.requireOwnerId(VIEW_OWN_INTERNAL_REQUESTS);
        return repository.findDetail(ownerId, requestId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud no encontrada."));
    }

    private InternalRequestResponseDTO toResponse(InternalRequestRow row) {
        if ("EMITIDA".equals(row.status()) != (row.certificate() != null)) {
            log.warn("Inconsistent certificate metadata for internal request {}", row.requestId());
        }
        return mapper.toResponse(row);
    }
}
