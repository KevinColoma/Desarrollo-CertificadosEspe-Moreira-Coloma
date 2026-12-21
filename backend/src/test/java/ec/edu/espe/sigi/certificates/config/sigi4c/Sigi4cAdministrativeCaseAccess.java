package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.Analyst;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewAccess;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupAccess;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import static ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cDemoAdministrativePolicy.Permission.*;

/** Adaptacion explicita de la politica H2 a los servicios del modulo. */
final class Sigi4cAdministrativeCaseAccess implements AdministrativeCaseAccess, ExternalReviewAccess, AdministrativeFollowupAccess {
    private final Sigi4cDemoAdministrativePolicy policy;
    private final MockIdentityService identities;
    Sigi4cAdministrativeCaseAccess(Sigi4cDemoAdministrativePolicy policy,MockIdentityService identities) {
        this.policy=policy; this.identities=identities;
    }
    @Override public Scope readScope() {
        try { return new Scope(policy.require(VIEW_EXTERNAL_CASES),true); }
        catch(AccessDeniedException denied) { return new Scope(policy.require(VIEW_ASSIGNED_EXTERNAL_CASES),false); }
    }
    @Override public long requireAssigner() { return policy.require(ASSIGN_EXTERNAL_CASE); }
    @Override public long requireAnalyst() { return policy.require(START_ASSIGNED_EXTERNAL_CASE); }
    @Override public long requireReviewer() { return policy.require(REVIEW_ASSIGNED_EXTERNAL_REQUEST); }
    @Override public long requireDownloader() { return policy.require(DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE); }
    @Override public long requireClarifier() { return policy.require(REGISTER_EXTERNAL_CLARIFICATION); }
    @Override public long requireCloser() { return policy.require(CLOSE_ASSIGNED_EXTERNAL_CASE); }
    @Override public List<Analyst> eligibleAnalysts() {
        requireAssigner();
        // El catalogo cerrado y la politica exigen alias+persona+rol; no basta con llamarse ANALISTA.
        return List.of("analista-uno","analista-dos").stream().map(identities::resolve)
                .flatMap(java.util.Optional::stream)
                .filter(actor -> policy.permissionsFor(actor).contains(START_ASSIGNED_EXTERNAL_CASE.name())
                        && policy.permissionsFor(actor).contains(VIEW_ASSIGNED_EXTERNAL_CASES.name()))
                .map(actor -> new Analyst(actor.personId(),actor.displayName())).toList();
    }
}
