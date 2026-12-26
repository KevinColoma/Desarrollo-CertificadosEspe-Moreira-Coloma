/**
 * Archivo: InternalRequestPageResponseDTO.java. Modulo: certificados.
 * Devuelve una pagina de solicitudes internas y sus totales filtrados.
 */
package ec.edu.espe.sigi.certificates.core.dto.requests;

import java.util.List;

public record InternalRequestPageResponseDTO(List<InternalRequestResponseDTO> items, int page, int size,
                                             long totalElements, long totalPages) {
}
