/**
 * Archivo: InternalRequestRow.java. Modulo: certificados.
 * Proyecta el seguimiento interno y los metadatos de certificado de V2.
 */
package ec.edu.espe.sigi.certificates.core.repository.requests;

import java.time.LocalDateTime;

public record InternalRequestRow(long requestId, long participationId, String status,
                                 LocalDateTime requestedAt, CertificateSummary certificate) {

    public record CertificateSummary(long certificateId, String identifier, LocalDateTime issuedAt) {
    }
}
