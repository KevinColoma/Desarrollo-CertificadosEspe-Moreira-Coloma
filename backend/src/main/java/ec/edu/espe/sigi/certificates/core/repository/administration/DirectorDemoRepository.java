/**
 * Archivo: DirectorDemoRepository.java. Modulo: certificados.
 * Puerto de consultas y recibos tecnicos exclusivo de la demostracion.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.*;
import java.time.LocalDateTime;
import java.util.List;

public interface DirectorDemoRepository {
    Dashboard dashboard(Integer year, String department);
    List<Pending> pending(int page, int size, PendingFilter filter);
    long pendingCount();
    long pendingCount(PendingFilter filter);
    boolean lockDirector(long actor);
    Signature signature(long requestId);
    void insertSignature(long requestId, long reviewId, long actor, LocalDateTime now);
}
