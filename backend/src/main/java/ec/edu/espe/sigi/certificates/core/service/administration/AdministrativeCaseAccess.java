package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.Analyst;
import java.util.List;

/** Puerto de autorizacion del modulo. La unica implementacion se ensambla en el host H2. */
public interface AdministrativeCaseAccess {
    String VIEW_ALL = "VIEW_EXTERNAL_CASES";
    String VIEW_ASSIGNED = "VIEW_ASSIGNED_EXTERNAL_CASES";
    String ASSIGN = "ASSIGN_EXTERNAL_CASE";
    String START = "START_ASSIGNED_EXTERNAL_CASE";
    record Scope(long personId, boolean allCases) {}
    Scope readScope();
    long requireAssigner();
    long requireAnalyst();
    List<Analyst> eligibleAnalysts();
}
