/**
 * Archivo: ParticipationSummaryResponseDTO.java. Modulo: certificados.
 * Define los campos de una participacion en el listado.
 */
package ec.edu.espe.sigi.certificates.core.dto.research;

import java.time.LocalDateTime;
import java.util.List;

public record ParticipationSummaryResponseDTO(
        long participationId, String category, String name, String participationStatus,
        LocalDateTime startDate, LocalDateTime endDate, String directProjectStatus, List<String> functions
) {
}
