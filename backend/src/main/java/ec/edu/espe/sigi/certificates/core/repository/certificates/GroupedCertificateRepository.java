/**
 * Archivo: GroupedCertificateRepository.java. Modulo: certificados.
 * Puerto de persistencia de certificados agrupados con snapshot HTML y firmante asociado.
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface GroupedCertificateRepository {
    record Stored(long id, String identifier, String html, OffsetDateTime issuedAt, Long directorSignerId) {}

    void lockOwner(long ownerId);

    Optional<Stored> find(long ownerId, String selectionKey);

    Optional<Stored> findById(long ownerId, long id);

    List<Stored> findAllByOwner(long ownerId);

    long insert(long ownerId, String selectionKey, OffsetDateTime issuedAt, Long directorSignerId);

    void complete(long id, long ownerId, String identifier, String html, List<Long> participationIds);
}
