/**
 * Archivo: ParticipationPageResponseDTO.java. Modulo: certificados.
 * Define la respuesta paginada y el total de participaciones.
 */
package ec.edu.espe.sigi.certificates.core.dto.research;

import java.util.List;

public record ParticipationPageResponseDTO(
        List<ParticipationSummaryResponseDTO> items, int page, int size, long totalElements, long totalPages
) {
}
