package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.Detail;
import ec.edu.espe.sigi.certificates.core.exception.*;
import ec.edu.espe.sigi.certificates.core.repository.administration.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;

/** Una aclaracion y segunda revision de demostracion; cierre explicito, nunca automatico. */
public class AdministrativeFollowupService {
    private final AdministrativeCaseRepository cases;
    private final ExternalReviewRepository reviews;
    private final AdministrativeFollowupRepository repository;
    private final AdministrativeFollowupAccess access;
    private final TransactionTemplate write;
    private final TransactionTemplate read;
    private final Clock clock;
    private final boolean assignedClarifier;
    private final ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications;
    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }
    public AdministrativeFollowupService(AdministrativeCaseRepository cases,ExternalReviewRepository reviews,
            AdministrativeFollowupRepository repository,AdministrativeFollowupAccess access,PlatformTransactionManager manager,Clock clock) {
        this(cases,reviews,repository,access,manager,clock,false,null);
    }
    public AdministrativeFollowupService(AdministrativeCaseRepository cases,ExternalReviewRepository reviews,
            AdministrativeFollowupRepository repository,AdministrativeFollowupAccess access,PlatformTransactionManager manager,Clock clock,
            boolean assignedClarifier) {
        this(cases,reviews,repository,access,manager,clock,assignedClarifier,null);
    }
    public AdministrativeFollowupService(AdministrativeCaseRepository cases,ExternalReviewRepository reviews,
            AdministrativeFollowupRepository repository,AdministrativeFollowupAccess access,PlatformTransactionManager manager,Clock clock,
            boolean assignedClarifier,
            ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications) {
        this.cases=cases; this.reviews=reviews; this.repository=repository; this.access=access; this.clock=clock;
        this.assignedClarifier=assignedClarifier;
        this.notifications = notifications == null
                ? ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort.NO_OP : notifications;
        write=new TransactionTemplate(manager); read=new TransactionTemplate(manager);
        read.setReadOnly(true); read.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public ClarificationContext clarification(long caseId,long requestId) {
        long actor=access.requireClarifier();
        return read.execute(status -> context(caseId,requestId,actor));
    }
    public ClarificationContext clarify(long caseId,long requestId,UUID key,ClarificationInput input) {
        long actor=access.requireClarifier();
        if(key==null || input==null || input.observedReviewId()==null || input.observedReviewId()<=0
                || input.reference()==null || input.reference().isBlank() || input.reference().length()>120
                || input.summary()==null || input.summary().isBlank() || input.summary().length()>700)
            throw new BusinessException("Indica la revisión observada, una referencia (hasta 120 caracteres) y un resumen (hasta 700).");
        String reference=input.reference().trim();
        String summary=input.summary().trim();
        try {
            return write.execute(status -> {
                var locked=cases.lock(new AdministrativeCaseAccess.Scope(actor,!assignedClarifier),caseId);
                if(locked==null || locked.analystId()==null) throw notFound();
                long analyst=locked.analystId();
                if(reviews.request(caseId,requestId,analyst,true)==null) throw notFound();
                var receipt=repository.receipt(key);
                if(receipt!=null) {
                    var previous=receipt.clarification();
                    if(receipt.caseId()!=caseId || receipt.requestId()!=requestId || previous.recordedBy()!=actor
                            || previous.observedReviewId()!=input.observedReviewId() || !previous.reference().equals(reference)
                            || !previous.summary().equals(summary)) throw conflict("La clave de reintento corresponde a otra aclaración.");
                    return context(caseId,requestId,actor);
                }
                var current=context(caseId,requestId,actor);
                var history=reviews.history(caseId,requestId,analyst);
                if(!"EN_REVISION".equals(locked.state()) || !"OBSERVADA".equals(current.state())
                        || current.clarification()!=null || history.size()!=1 || history.get(0).resolution()!=Resolution.OBSERVAR
                        || history.get(0).reviewId()!=input.observedReviewId()
                        || reviews.certificate(caseId,requestId,analyst)!=null)
                    throw conflict("Solo se admite aclarar la primera revisión OBSERVAR de una solicitud pendiente.");
                var now=LocalDateTime.ofInstant(clock.instant(),ZoneId.of("America/Guayaquil"));
                String original=Objects.toString(repository.observation(requestId),"");
                String appended=original+(original.isEmpty() ? "" : "\n")+"Aclaración ["+reference+"] "+now+" · actor "+actor+": "+summary;
                if(appended.length()>1000) throw new BusinessException("La aclaración no cabe completa en la observación V2. Reduce el resumen; no se truncó ni guardó información.");
                repository.insertClarification(key,caseId,requestId,input.observedReviewId(),actor,now,reference,summary);
                if(repository.reopen(caseId,requestId,appended)!=1) throw conflict("La solicitud ya cambió de estado.");
                notifications.clarificationRegistered(caseId, requestId, key, actor);
                return context(caseId,requestId,actor);
            });
        } catch(DataIntegrityViolationException ex) { throw conflict("Ya existe una aclaración para esta solicitud o clave. No se guardaron cambios parciales."); }
    }
    public Detail close(long caseId) {
        long actor=access.requireCloser();
        return write.execute(status -> {
            var scope=new AdministrativeCaseAccess.Scope(actor,false);
            var locked=cases.lock(scope,caseId);
            if(locked==null) throw notFound();
            if(!Set.of("EN_REVISION","CERRADO").contains(locked.state())) throw conflict("El caso no está disponible para cierre.");
            var requests=repository.lockClosureRequests(caseId,actor);
            long owner=repository.caseOwner(caseId);
            if(requests.isEmpty() || requests.stream().anyMatch(request ->
                    request.ownerId()!=owner || !Long.valueOf(owner).equals(request.participationOwner())
                    || switch(request.state()) {
                        case "EMITIDA" -> request.certificateCount()!=1;
                        case "DENEGADA","CERRADA_SIN_EMISION" -> request.certificateCount()!=0;
                        default -> true;
                    })) throw conflict("No se puede cerrar: hay solicitudes pendientes, certificados incompatibles o relaciones incoherentes.");
            var closedAt=repository.closedAt(caseId);
            if("CERRADO".equals(locked.state())) {
                if(closedAt==null) throw conflict("El cierre no tiene una fecha válida.");
                return cases.detail(scope,caseId);
            }
            if(closedAt!=null || repository.close(caseId,actor,LocalDateTime.ofInstant(clock.instant(),ZoneId.of("America/Guayaquil")))!=1)
                throw conflict("El caso cambió de estado. Actualiza el detalle.");
            notifications.caseClosed(caseId, actor);
            return cases.detail(scope,caseId);
        });
    }
    private ClarificationContext context(long caseId,long requestId,long actor) {
        var scope=new AdministrativeCaseAccess.Scope(actor,!assignedClarifier);
        var detail=cases.detail(scope,caseId);
        if(detail==null || detail.caseInfo().analystId()==null) throw notFound();
        long analyst=detail.caseInfo().analystId();
        var request=reviews.request(caseId,requestId,analyst,false);
        if(request==null) throw notFound();
        var observed=reviews.history(caseId,requestId,analyst).stream().filter(r -> r.resolution()==Resolution.OBSERVAR).findFirst().orElse(null);
        return new ClarificationContext(caseId,requestId,request.state(),observed==null ? null : observed.reviewId(),
                observed==null ? null : observed.reason(),repository.clarification(scope,caseId,requestId));
    }
    private Conflict conflict(String message) { return new Conflict(message); }
    private ResourceNotFoundException notFound() { return new ResourceNotFoundException("No se encontró el caso/solicitud disponible para esta operación."); }
}
