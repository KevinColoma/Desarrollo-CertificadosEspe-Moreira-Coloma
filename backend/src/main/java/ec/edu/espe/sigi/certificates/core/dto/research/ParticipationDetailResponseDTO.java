/**
 * Archivo: ParticipationDetailResponseDTO.java. Modulo: certificados.
 * Define el detalle de la participacion, su destino y sus colecciones.
 */
package ec.edu.espe.sigi.certificates.core.dto.research;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ParticipationDetailResponseDTO(
        long participationId, String category, String name, String participationStatus,
        LocalDateTime startDate, LocalDateTime endDate, String observation, List<Function> functions,
        DirectProject directProject, Activity activity, List<RelatedProject> relatedProjects
) {

    public record Function(String name, String description) {
    }

    public record DirectProject(long projectId, String code, String name, String status, LocalDateTime startDate,
                                LocalDateTime endDate, LocalDateTime settlementDate, String statusObservation) {
    }

    public record RelatedProject(long projectId, String code, String name, String status, String linkObservation) {
    }

    public record Activity(long activityId, String name, String description, CategoryDetails categoryDetails) {
    }

    public sealed interface CategoryDetails permits BookDetails, PublicationDetails, GroupDetails, NetworkDetails {
    }

    public record BookDetails(long bookId, String isbn, String publisher, String edition, String language,
                              LocalDateTime publicationDate) implements CategoryDetails {
    }

    public record PublicationDetails(long publicationId, String doi, String journal, LocalDateTime publicationDate,
                                     BigDecimal sjr, String quartile, Long hIndex, String issn)
            implements CategoryDetails {
    }

    public record GroupDetails(long groupId, String code, String institutionalStatus) implements CategoryDetails {
    }

    public record NetworkDetails(long networkId, String scope, String institutionalStatus) implements CategoryDetails {
    }
}
