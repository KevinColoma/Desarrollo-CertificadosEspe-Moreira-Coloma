package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.*;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;
import java.time.LocalDateTime;
import java.util.List;

public interface AdministrativeCaseRepository {
    record Locked(String state, Long analystId, Long assignerId, LocalDateTime assignedAt, LocalDateTime startedAt) {}
    long count(Scope scope, CaseFilter filter);
    List<Case> list(Scope scope, int page, int size, CaseFilter filter);
    Detail detail(Scope scope, long caseId);
    Locked lock(Scope scope, long caseId);
    boolean lockEnabledAnalyst(long analystId);
    int assign(long caseId, long analystId, long assignerId, LocalDateTime now);
    int start(long caseId, long analystId, LocalDateTime now);
}
