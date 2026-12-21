/**
 * Archivo: DirectorDemoRepository.java. Modulo: certificados.
 * Puerto de consultas y recibos tecnicos exclusivo de la demostracion.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.*;
import java.time.LocalDateTime;
import java.util.List;

public interface DirectorDemoRepository {
    Dashboard dashboard();
    List<Pending> pending(int page, int size);
    long pendingCount();
    boolean lockDirector(long actor);
    Signature signature(long requestId);
    void insertSignature(long requestId, long reviewId, long actor, LocalDateTime now);
}
