/**
 * Archivo: GroupedCertificateRepository.java. Modulo: certificados.
 * Puerto de persistencia opt-in; su unica implementacion es H2 en src/test.
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface GroupedCertificateRepository {
    record Stored(long id, String identifier, String html) {}
    void lockOwner(long ownerId);
    Optional<Stored> find(long ownerId, String selectionKey);
    long insert(long ownerId, String selectionKey, OffsetDateTime issuedAt);
    void complete(long id, long ownerId, String identifier, String html, List<Long> participationIds);
}
