package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import java.time.LocalDateTime;
import java.util.List;

public interface ExternalReviewRepository {
    record Request(long requestId, long personId, long participationId, String state, LocalDateTime requestedAt) {}
    record PdfSource(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {}
    Request request(long caseId, long requestId, long actorId, boolean lock);
    List<Review> history(long caseId, long requestId, long actorId);
    Certificate certificate(long caseId, long requestId, long actorId);
    Clarification clarification(long caseId,long requestId,long actorId);
    default ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.Signature signature(
            long caseId,long requestId,long actorId) { return null; }
    void insertReview(long requestId, long actorId, LocalDateTime now, Resolution resolution, String reason);
    int transition(long caseId, long requestId, long actorId, String previous, String next);
    void insertCertificate(long requestId, String identifier, LocalDateTime now);
    PdfSource pdfSource(long caseId, long requestId, long actorId);
    default PdfSource pendingPreviewSource(long caseId, long requestId, long analystId) { return null; }
}
