package ec.edu.espe.sigi.certificates.core.dto.administration;

import java.time.LocalDateTime;
import java.util.List;

/** Decisiones manuales sinteticas: no expresa criterios institucionales. */
public final class ExternalReviewDTO {
    private ExternalReviewDTO() {}
    public enum Resolution { EMITIR, OBSERVAR, NO_EMITIR }
    public record Decision(Resolution resolution, String reason, Long expectedReviewId) {
        public Decision(Resolution resolution,String reason) { this(resolution,reason,null); }
    }
    public record Review(long reviewId, long analystId, LocalDateTime reviewedAt, Resolution resolution, String reason) {}
    public record Certificate(long certificateId, String identifier, LocalDateTime issuedAt) {}
    public record Clarification(long clarificationId,long observedReviewId,long recordedBy,LocalDateTime recordedAt,
                                String reference,String summary) {}
    public record ClarificationInput(Long observedReviewId,String reference,String summary) {}
    public record ClarificationContext(long caseId,long requestId,String state,Long observedReviewId,
                                       String observedReason,Clarification clarification) {}
    public record History(long caseId, long requestId, String state, Certificate certificate, List<Review> reviews,
                          Clarification clarification, DirectorDemoDTO.Signature signature) {
        public History(long caseId,long requestId,String state,Certificate certificate,List<Review> reviews,Clarification clarification) {
            this(caseId,requestId,state,certificate,reviews,clarification,null);
        }
        public History(long caseId,long requestId,String state,Certificate certificate,List<Review> reviews) {
            this(caseId,requestId,state,certificate,reviews,null);
        }
    }
}
