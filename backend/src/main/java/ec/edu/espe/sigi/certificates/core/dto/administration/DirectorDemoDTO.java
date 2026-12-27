/**
 * Archivo: DirectorDemoDTO.java. Modulo: certificados.
 * Contratos del panel y confirmacion tecnica de firma, sin validez institucional.
 */
package ec.edu.espe.sigi.certificates.core.dto.administration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class DirectorDemoDTO {
    private DirectorDemoDTO() {}
    public record Department(String department, long projects) {}
    public record Metric(String label, long value) {}
    public record CategoryKpi(String key, String label, long total, List<Metric> details) {}
    public record DepartmentProduction(String department, long projects, long books, long publications,
                                       long groups, long networks, long total) {}
    public record PublicationYear(int year, long count) {}
    public record YearCount(int year, long count) {}
    public record QuartileCount(String quartile, long count) {}
    public record Operational(long pendingSignatures, long receivedCases, long assignedCases,
                              long inReviewCases, long openCases, long closedCases,
                              long issuedCertificates, long groupedCertificates) {}
    public record Quality(long booksWithIsbn, long publicationsWithDoi, long publicationsWithQuartile,
                          long projectsWithDepartment, long totalBooks, long totalPublications,
                          long totalProjects) {}
    public record Dashboard(LocalDateTime generatedAt, long totalProjects, long finishedProjects,
                            long ongoingProjects, List<Department> departments, List<CategoryKpi> categories,
                            List<DepartmentProduction> productionByDepartment,
                            List<PublicationYear> publicationsByYear,
                            List<QuartileCount> publicationsByQuartile,
                            List<YearCount> projectsByYear, Operational operational, Quality quality) {}
    public record Pending(long caseId, long requestId, long reviewId, String applicantName,
                          String title, String analystName, LocalDateTime reviewedAt) {}
    public record PendingPage(List<Pending> content, long totalElements, int page, int size) {}
    public record PendingFilter(String query, LocalDate from, LocalDate to) {}
    public record PendingDetail(AdministrativeCaseDTO.Case caseInfo, String summary,
                                AdministrativeCaseDTO.Request request, List<ExternalReviewDTO.Review> reviews) {}
    public record Confirm(Long expectedReviewId) {}
    public record Signature(long caseId, long requestId, long reviewId, long confirmedBy,
                            LocalDateTime confirmedAt, long certificateId, String identifier) {}
}
