package ec.edu.espe.sigi.certificates.core.repository.reception;

import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Puerto del laboratorio, sin entidad JPA ni implementacion Oracle. */
public interface ReceptionRepository {
    record Receipt(long actorId, String fingerprint, long caseId) {}
    List<ApplicantCandidate> searchApplicants(String query);
    Applicant applicant(String identification);
    boolean lockApplicant(long personId);
    boolean available(long personId, long participationId);
    Receipt receipt(UUID key);
    long insertCase(Create input, LocalDateTime receivedAt);
    void insertRequest(long caseId, long personId, long participationId, LocalDateTime now);
    void insertReceipt(UUID key, long actorId, String fingerprint, long caseId, String sender);
    Detail detail(long caseId);
}
