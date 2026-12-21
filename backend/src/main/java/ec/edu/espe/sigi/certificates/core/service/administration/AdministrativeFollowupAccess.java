package ec.edu.espe.sigi.certificates.core.service.administration;

/** Autoridades separadas, exclusivamente provistas por el ensamblaje H2. */
public interface AdministrativeFollowupAccess {
    String CLARIFY = "REGISTER_EXTERNAL_CLARIFICATION";
    String CLOSE = "CLOSE_ASSIGNED_EXTERNAL_CASE";
    long requireClarifier();
    long requireCloser();
}
