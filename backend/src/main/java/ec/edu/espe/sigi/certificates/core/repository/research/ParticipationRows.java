/**
 * Archivo: ParticipationRows.java. Modulo: certificados.
 * Representa las filas de proyeccion antes del ensamblado del portafolio.
 */
package ec.edu.espe.sigi.certificates.core.repository.research;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.Activity;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.DirectProject;

import java.time.LocalDateTime;

public final class ParticipationRows {

    private ParticipationRows() {
    }

    public record Summary(long id, String category, String name, String status, LocalDateTime startDate,
                          LocalDateTime endDate, String directProjectStatus) {
    }

    public record Detail(Summary summary, String observation, DirectProject directProject, Activity activity) {
    }

    public record Function(long participationId, String name, String description) {
    }
}
