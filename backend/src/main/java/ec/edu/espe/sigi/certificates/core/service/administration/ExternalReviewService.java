package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.exception.*;
import ec.edu.espe.sigi.certificates.core.repository.administration.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Decision inicial o segunda revision tras aclaracion; misma emision atomica, sin generar PDF. */
public class ExternalReviewService {
    private static final String STATE_APPROVED = "APROBADA";
    private static final String STATE_ISSUED = "EMITIDA";
    private final ExternalReviewRepository repository;
    private final AdministrativeCaseRepository cases;
    private final ExternalReviewAccess access;
    private final TransactionTemplate write;
    private final TransactionTemplate read;
    private final Clock clock;
    private final BooleanSupplier signatureRequired;
    private final Supplier<String> certificatePrefix;
    private final ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications;
    public static class Conflict extends RuntimeException {
        public Conflict() { super("La solicitud ya fue resuelta o el caso no está en revisión. Actualiza el detalle."); }
    }
    public ExternalReviewService(ExternalReviewRepository repository,AdministrativeCaseRepository cases,
                                 ExternalReviewAccess access,PlatformTransactionManager manager,Clock clock) {
        this(repository,cases,access,manager,clock,() -> false,() -> "CERT");
    }
    public ExternalReviewService(ExternalReviewRepository repository,AdministrativeCaseRepository cases,
                                 ExternalReviewAccess access,PlatformTransactionManager manager,Clock clock,boolean signatureRequired) {
        this(repository,cases,access,manager,clock,() -> signatureRequired,() -> "CERT");
    }
    public ExternalReviewService(ExternalReviewRepository repository,AdministrativeCaseRepository cases,
                                 ExternalReviewAccess access,PlatformTransactionManager manager,Clock clock,
                                 boolean signatureRequired,String certificatePrefix) {
        this(repository,cases,access,manager,clock,() -> signatureRequired,() -> certificatePrefix);
    }
    public ExternalReviewService(ExternalReviewRepository repository,AdministrativeCaseRepository cases,
                                 ExternalReviewAccess access,PlatformTransactionManager manager,Clock clock,
                                 BooleanSupplier signatureRequired,Supplier<String> certificatePrefix) {
        this(repository, cases, access, manager, clock, signatureRequired, certificatePrefix, null);
    }
    public ExternalReviewService(ExternalReviewRepository repository,AdministrativeCaseRepository cases,
                                 ExternalReviewAccess access,PlatformTransactionManager manager,Clock clock,
                                 BooleanSupplier signatureRequired,Supplier<String> certificatePrefix,
                                 ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications) {
        this.repository=repository; this.cases=cases; this.access=access; this.clock=clock;
        this.signatureRequired=Objects.requireNonNull(signatureRequired, "signatureRequired");
        this.certificatePrefix=Objects.requireNonNull(certificatePrefix, "certificatePrefix");
        this.notifications = notifications == null
                ? ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort.NO_OP : notifications;
        write=new TransactionTemplate(manager); read=new TransactionTemplate(manager);
        read.setReadOnly(true); read.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public History history(long caseId,long requestId) {
        long actor=access.requireReviewer();
        return read.execute(status -> current(caseId,requestId,actor));
    }
    public History decide(long caseId,long requestId,Decision decision) {
        long actor=access.requireReviewer();
        if(decision==null || decision.resolution()==null || (decision.reason()!=null && decision.reason().length()>1000)
                || (decision.expectedReviewId()!=null && decision.expectedReviewId()<0))
            throw new BusinessException("Selecciona una resolución y un motivo de hasta 1000 caracteres.");
        String reason=decision.reason()==null ? "" : decision.reason().trim();
        if(decision.resolution()!=Resolution.EMITIR && reason.isEmpty())
            throw new BusinessException("Indica un motivo para observar o no emitir.");
        return write.execute(status -> {
            var locked=cases.lock(new AdministrativeCaseAccess.Scope(actor,false),caseId);
            if(locked==null) throw notFound();
            if(!"EN_REVISION".equals(locked.state())) throw new Conflict();
            var request=repository.request(caseId,requestId,actor,true);
            if(request==null) throw notFound();
            var before=current(caseId,requestId,actor);
            long version=decision.expectedReviewId()==null ? 0 : decision.expectedReviewId();
            var clarification=before.clarification();
            boolean second=version>0;
            if(second && (clarification==null || clarification.observedReviewId()!=version
                    || before.reviews().isEmpty() || before.reviews().get(0).reviewId()!=version
                    || before.reviews().get(0).resolution()!=Resolution.OBSERVAR)) throw new Conflict();
            boolean requiresSignature = signatureRequired.getAsBoolean();
            String finalState=switch(decision.resolution()) {
                case EMITIR -> requiresSignature ? STATE_APPROVED : STATE_ISSUED;
                case OBSERVAR -> "OBSERVADA"; case NO_EMITIR -> "DENEGADA";
            };
            int index=second ? 1 : 0;
            if(before.reviews().size()>index) {
                var previous=before.reviews().get(index);
                if(previous.analystId()==actor && previous.resolution()==decision.resolution()
                        && Objects.toString(previous.reason(),"").equals(reason)
                        && ((!second && clarification!=null)
                         || (finalState.equals(before.state()) && (before.certificate()!=null)==(decision.resolution()==Resolution.EMITIR && !requiresSignature))
                         || (requiresSignature && decision.resolution()==Resolution.EMITIR && STATE_ISSUED.equals(before.state()) && before.certificate()!=null)))
                    return before; // Un replay viejo nunca se convierte en la segunda decision.
                throw new Conflict();
            }
            String initial=second ? "EN_REVISION" : "REGISTRADA";
            if(before.reviews().size()!=index || !initial.equals(request.state()) || before.certificate()!=null) throw new Conflict();
            var now=LocalDateTime.ofInstant(clock.instant(),ZoneId.of("America/Guayaquil"));
            repository.insertReview(requestId,actor,now,decision.resolution(),reason);
            if(decision.resolution()==Resolution.EMITIR) {
                transition(caseId,requestId,actor,initial,STATE_APPROVED);
                if (!requiresSignature) {
                    repository.insertCertificate(requestId,certificatePrefix.get()+"-"+now.getYear()+"-"+requestId,now);
                    transition(caseId,requestId,actor,STATE_APPROVED,STATE_ISSUED);
                }
            } else transition(caseId,requestId,actor,initial,finalState);
            long reviewOrdinal=second ? 2L : 1L;
            if(decision.resolution()==Resolution.EMITIR && requiresSignature)
                notifications.requestPendingSignature(caseId,requestId,reviewOrdinal,actor);
            else if(decision.resolution()==Resolution.OBSERVAR)
                notifications.requestObserved(caseId,requestId,reviewOrdinal,actor);
            else if(decision.resolution()==Resolution.NO_EMITIR)
                notifications.requestDenied(caseId,requestId,reviewOrdinal,actor);
            return current(caseId,requestId,actor);
        });
    }
    private void transition(long caseId,long requestId,long actor,String previous,String next) {
        if(repository.transition(caseId,requestId,actor,previous,next)!=1) throw new Conflict();
    }
    private History current(long caseId,long requestId,long actor) {
        var request=repository.request(caseId,requestId,actor,false); if(request==null) throw notFound();
        return new History(caseId,requestId,request.state(),repository.certificate(caseId,requestId,actor),
                repository.history(caseId,requestId,actor),repository.clarification(caseId,requestId,actor),
                repository.signature(caseId,requestId,actor));
    }
    private ResourceNotFoundException notFound() { return new ResourceNotFoundException("No se encontró la solicitud asignada en este caso."); }
}
