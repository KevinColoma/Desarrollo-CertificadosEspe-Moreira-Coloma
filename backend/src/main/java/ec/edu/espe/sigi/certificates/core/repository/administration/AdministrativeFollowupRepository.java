package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface AdministrativeFollowupRepository {
    record Receipt(UUID key,long caseId,long requestId,Clarification clarification) {}
    record ClosureRequest(long requestId,String state,long ownerId,Long participationOwner, long certificateCount) {}
    Receipt receipt(UUID key);
    Clarification clarification(Scope scope,long caseId,long requestId);
    String observation(long requestId);
    void insertClarification(UUID key,long caseId,long requestId,long reviewId,long actorId,LocalDateTime now,String reference,String summary);
    int reopen(long caseId,long requestId,String observation);
    List<ClosureRequest> lockClosureRequests(long caseId,long actorId);
    long caseOwner(long caseId);
    LocalDateTime closedAt(long caseId);
    int close(long caseId,long actorId,LocalDateTime now);
}
