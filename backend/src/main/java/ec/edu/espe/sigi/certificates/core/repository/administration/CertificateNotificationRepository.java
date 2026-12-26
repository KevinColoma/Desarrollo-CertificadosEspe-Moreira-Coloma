/**
 * Archivo: CertificateNotificationRepository.java. Modulo: certificados.
 * Lectura de firmas confirmadas y registro minimo de avisos leidos por actor.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import java.time.LocalDateTime;
import java.util.List;

public interface CertificateNotificationRepository {
    record Signed(long requestId, long caseId, LocalDateTime confirmedAt) {}
    List<Signed> unread(long actorId);
    boolean markRead(long actorId, long requestId);
}
