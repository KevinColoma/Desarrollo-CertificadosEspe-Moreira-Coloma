/**
 * Archivo: InternalRequestResponseDTO.java. Modulo: certificados.
 * Expone el estado registrado y el resumen opcional de certificado.
 */
package ec.edu.espe.sigi.certificates.core.dto.requests;

import java.time.OffsetDateTime;

public record InternalRequestResponseDTO(long requestId, long participationId, String status,
                                         OffsetDateTime requestedAt, CertificateSummary certificate) {

    public record CertificateSummary(long certificateId, String identifier, OffsetDateTime issuedAt) {
    }
}
