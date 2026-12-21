/**
 * Archivo: DirectorDemoDTO.java. Modulo: certificados.
 * Contratos del panel y confirmacion tecnica de firma, sin validez institucional.
 */
package ec.edu.espe.sigi.certificates.core.dto.administration;

import java.time.LocalDateTime;
import java.util.List;

public final class DirectorDemoDTO {
    private DirectorDemoDTO() {}
    public record Department(String department, long projects) {}
    public record Dashboard(long totalProjects, long finishedProjects, long ongoingProjects,
                            List<Department> departments) {}
    public record Pending(long caseId, long requestId, long reviewId, String applicantName,
                          String title, String analystName, LocalDateTime reviewedAt) {}
    public record PendingPage(List<Pending> content, long totalElements, int page, int size) {}
    public record Confirm(Long expectedReviewId) {}
    public record Signature(long caseId, long requestId, long reviewId, long confirmedBy,
                            LocalDateTime confirmedAt, long certificateId, String identifier) {}
}
