/**
 * Archivo: DirectorDemoService.java. Modulo: certificados.
 * Firma simulada atomica sobre las mismas solicitudes y revisiones externas.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO;
import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO;
import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.Resolution;
import ec.edu.espe.sigi.certificates.core.exception.*;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import ec.edu.espe.sigi.certificates.core.repository.administration.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

public final class DirectorDemoService {
    public static final String SIGN = "CONFIRM_EXTERNAL_SIGNATURE";
    public static final String DASHBOARD = "VIEW_DIRECTOR_DASHBOARD";
    private static final String STATE_APPROVED = "APROBADA";
    private final DirectorDemoRepository repository;
    private final AdministrativeCaseRepository cases;
    private final ExternalReviewRepository reviews;
    private final LongSupplier signer;
    private final LongSupplier viewer;
    private final TransactionTemplate write;
    private final TransactionTemplate read;
    private final Clock clock;
    private final BiFunction<CertificateDocumentMetadata, CertificatePreviewContext, byte[]> previewGenerator;
    private final Supplier<String> certificatePrefix;
    public static final class Conflict extends RuntimeException {
        public Conflict() { super("La solicitud no está pendiente de esta firma o cambió de estado. Actualiza la bandeja."); }
    }
    public DirectorDemoService(DirectorDemoRepository repository, AdministrativeCaseRepository cases,
            ExternalReviewRepository reviews, LongSupplier signer, LongSupplier viewer,
            PlatformTransactionManager manager, Clock clock) {
        this(repository, cases, reviews, signer, viewer, manager, clock, null, () -> "CERT");
    }
    public DirectorDemoService(DirectorDemoRepository repository, AdministrativeCaseRepository cases,
            ExternalReviewRepository reviews, LongSupplier signer, LongSupplier viewer,
            PlatformTransactionManager manager, Clock clock,
            BiFunction<CertificateDocumentMetadata, CertificatePreviewContext, byte[]> previewGenerator) {
        this(repository, cases, reviews, signer, viewer, manager, clock, previewGenerator, () -> "CERT");
    }
    public DirectorDemoService(DirectorDemoRepository repository, AdministrativeCaseRepository cases,
            ExternalReviewRepository reviews, LongSupplier signer, LongSupplier viewer,
            PlatformTransactionManager manager, Clock clock,
            BiFunction<CertificateDocumentMetadata, CertificatePreviewContext, byte[]> previewGenerator,
            String certificatePrefix) {
        this(repository, cases, reviews, signer, viewer, manager, clock, previewGenerator, () -> certificatePrefix);
    }
    public DirectorDemoService(DirectorDemoRepository repository, AdministrativeCaseRepository cases,
            ExternalReviewRepository reviews, LongSupplier signer, LongSupplier viewer,
            PlatformTransactionManager manager, Clock clock,
            BiFunction<CertificateDocumentMetadata, CertificatePreviewContext, byte[]> previewGenerator,
            Supplier<String> certificatePrefix) {
        this.repository=repository; this.cases=cases; this.reviews=reviews;
        this.signer=signer; this.viewer=viewer; this.clock=clock;
        this.previewGenerator=previewGenerator;
        this.certificatePrefix=Objects.requireNonNull(certificatePrefix, "certificatePrefix");
        write=new TransactionTemplate(manager); read=new TransactionTemplate(manager);
        read.setReadOnly(true); read.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public Dashboard dashboardSummary() { viewer.getAsLong(); return read.execute(status -> repository.dashboard()); }
    public PendingPage pending(int page,int size) {
        signer.getAsLong();
        if(page<0 || size<1 || size>100) throw new BusinessException("La página o el tamaño no son válidos.");
        return read.execute(status -> new PendingPage(repository.pending(page,size),repository.pendingCount(),page,size));
    }
    public PendingDetail pendingDetail(long caseId, long requestId) {
        long actor = signer.getAsLong();
        return read.execute(status -> {
            var detail = cases.detail(new AdministrativeCaseAccess.Scope(actor, true), caseId);
            if (detail == null) throw new ResourceNotFoundException("No se encontró la solicitud externa.");
            var request = detail.requests().stream().filter(item -> item.requestId() == requestId).findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró la solicitud externa."));
            if (!STATE_APPROVED.equals(request.state())) throw new Conflict();
            return new PendingDetail(detail.caseInfo(), detail.summary(), request,
                    reviews.history(caseId, requestId, detail.caseInfo().analystId()));
        });
    }
    public byte[] preview(long caseId, long requestId) {
        long actor = signer.getAsLong();
        if (previewGenerator == null) throw new PdfGenerationException();
        return read.execute(status -> {
            var detail = cases.detail(new AdministrativeCaseAccess.Scope(actor, true), caseId);
            if (detail == null) throw new ResourceNotFoundException("No se encontró la solicitud externa.");
            var request = detail.requests().stream().filter(item -> item.requestId() == requestId).findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró la solicitud externa."));
            if (!STATE_APPROVED.equals(request.state())) throw new Conflict();
            var source = reviews.pendingPreviewSource(caseId, requestId, detail.caseInfo().analystId());
            if (source == null) throw new PdfGenerationException();
            return previewGenerator.apply(source.metadata(), source.context());
        });
    }
    public Signature confirm(long caseId,long requestId,Confirm input) {
        long actor=signer.getAsLong();
        if(input==null || input.expectedReviewId()==null || input.expectedReviewId()<=0)
            throw new BusinessException("Indica la revisión favorable que deseas confirmar.");
        return write.execute(status -> {
            // Mismo orden de bloqueos que revision/aclaracion/cierre: caso, solicitud.
            var locked=cases.lock(new AdministrativeCaseAccess.Scope(actor,true),caseId);
            if(locked==null || locked.analystId()==null) throw new ResourceNotFoundException("No se encontró la solicitud externa.");
            long analyst=locked.analystId();
            var request=reviews.request(caseId,requestId,analyst,true);
            if(request==null) throw new ResourceNotFoundException("No se encontró la solicitud externa.");
            if(!repository.lockDirector(actor)) throw new org.springframework.security.access.AccessDeniedException("Director role required.");
            var receipt=repository.signature(requestId);
            if(receipt!=null) {
                if(receipt.caseId()!=caseId || receipt.reviewId()!=input.expectedReviewId() || !"EMITIDA".equals(request.state()))
                    throw new Conflict();
                return receipt;
            }
            var history=reviews.history(caseId,requestId,analyst);
            if(!"EN_REVISION".equals(locked.state()) || !STATE_APPROVED.equals(request.state()) || history.isEmpty()
                    || history.get(history.size()-1).reviewId()!=input.expectedReviewId()
                    || history.get(history.size()-1).resolution()!=Resolution.EMITIR
                    || history.get(history.size()-1).analystId()!=analyst
                    || reviews.certificate(caseId,requestId,analyst)!=null) throw new Conflict();
            var now=LocalDateTime.ofInstant(clock.instant(),ZoneId.of("America/Guayaquil"));
            reviews.insertCertificate(requestId,certificatePrefix.get()+"-"+now.getYear()+"-"+requestId,now);
            repository.insertSignature(requestId,input.expectedReviewId(),actor,now);
            if(reviews.transition(caseId,requestId,analyst,STATE_APPROVED,"EMITIDA")!=1) throw new Conflict();
            var result=repository.signature(requestId);
            if(result==null) throw new Conflict();
            return result;
        });
    }
}
