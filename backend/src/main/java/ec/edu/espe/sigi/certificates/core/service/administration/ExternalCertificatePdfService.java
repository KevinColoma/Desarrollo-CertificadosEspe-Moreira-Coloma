package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.exception.*;
import ec.edu.espe.sigi.certificates.core.model.certificates.*;
import ec.edu.espe.sigi.certificates.core.repository.administration.ExternalReviewRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.function.BiFunction;

/** Descarga sin escrituras: fallar al renderizar no revierte ni repite una emision confirmada. */
public class ExternalCertificatePdfService {
    private final ExternalReviewRepository repository;
    private final ExternalReviewAccess access;
    private final TransactionTemplate read;
    private final BiFunction<CertificateDocumentMetadata,CertificatePreviewContext,byte[]> generator;
    private final BiFunction<CertificateDocumentMetadata,CertificatePreviewContext,byte[]> previewGenerator;
    public ExternalCertificatePdfService(ExternalReviewRepository repository,ExternalReviewAccess access,
            PlatformTransactionManager manager,BiFunction<CertificateDocumentMetadata,CertificatePreviewContext,byte[]> generator) {
        this(repository,access,manager,generator,generator);
    }
    public ExternalCertificatePdfService(ExternalReviewRepository repository,ExternalReviewAccess access,
            PlatformTransactionManager manager,BiFunction<CertificateDocumentMetadata,CertificatePreviewContext,byte[]> generator,
            BiFunction<CertificateDocumentMetadata,CertificatePreviewContext,byte[]> previewGenerator) {
        this.repository=repository; this.access=access; this.generator=generator;
        this.previewGenerator=previewGenerator;
        read=new TransactionTemplate(manager); read.setReadOnly(true);
        read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }
    public byte[] generate(long caseId,long requestId) {
        var source=source(caseId,requestId,access.requireDownloader());
        return generator.apply(source.metadata(),source.context());
    }
    public byte[] preview(long caseId,long requestId) {
        var source=source(caseId,requestId,access.requireDownloader());
        return previewGenerator.apply(source.metadata(),source.context());
    }
    private ExternalReviewRepository.PdfSource source(long caseId,long requestId,long actor) {
        var source=read.execute(status -> {
            var request=repository.request(caseId,requestId,actor,false);
            if(request==null) throw new ResourceNotFoundException("No se encontró la solicitud asignada.");
            if(!"EMITIDA".equals(request.state()) || repository.certificate(caseId,requestId,actor)==null)
                throw new BusinessException("Esta solicitud no tiene un certificado emitido.");
            return repository.pdfSource(caseId,requestId,actor);
        });
        if(source==null) throw new PdfGenerationException();
        return source;
    }
}
