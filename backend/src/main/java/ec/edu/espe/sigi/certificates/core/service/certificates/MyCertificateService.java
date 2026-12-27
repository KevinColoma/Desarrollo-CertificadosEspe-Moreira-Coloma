/**
 * Archivo: MyCertificateService.java. Modulo: certificados.
 * Lista paginada de los certificados emitidos al titular autenticado.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.MyCertificateDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.certificates.MyCertificateRepository;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.stereotype.Service;

import java.util.Locale;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS;

@Service
public class MyCertificateService {

    private final MyCertificateRepository repository;
    private final OwnResourceAccess access;

    public MyCertificateService(MyCertificateRepository repository, OwnResourceAccess access) {
        this.repository = repository;
        this.access = access;
    }

    public MyCertificateDTO.Page list(int page, int size, String kind, String query, Integer year) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException("La página o el tamaño no son válidos.");
        }
        MyCertificateDTO.Kind parsedKind = null;
        if (kind != null && !kind.isBlank()) {
            try {
                parsedKind = MyCertificateDTO.Kind.valueOf(kind.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException invalid) {
                throw new BusinessException("El tipo de certificado no es válido.");
            }
        }
        String trimmedQuery = query == null ? null : query.trim();
        if (trimmedQuery != null && trimmedQuery.isEmpty()) {
            trimmedQuery = null;
        }
        if (trimmedQuery != null && trimmedQuery.length() > 100) {
            throw new BusinessException("La búsqueda admite hasta 100 caracteres.");
        }
        if (year != null && (year < 2000 || year > 2100)) {
            throw new BusinessException("El año debe estar entre 2000 y 2100.");
        }
        long owner = access.requireOwnerId(VIEW_OWN_INTERNAL_REQUESTS);
        var search = new MyCertificateRepository.Search(parsedKind, trimmedQuery, year, page, size);
        long total = repository.countByOwner(owner, search);
        var items = repository.findByOwner(owner, search);
        long totalPages = total / size + (total % size == 0 ? 0 : 1);
        return new MyCertificateDTO.Page(items, page, size, total, totalPages);
    }
}
