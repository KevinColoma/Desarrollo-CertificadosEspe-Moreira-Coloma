/**
 * Archivo: CertificateDocumentMetadata.java. Modulo: certificados.
 * Metadatos inmutables para preparar documentos, sin firma ni texto institucional.
 * No acredita titularidad: solo recibe el resultado de una consulta ya autorizada.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import java.time.OffsetDateTime;
import java.util.Objects;

public record CertificateDocumentMetadata(long requestId, long participationId, long certificateId,
                                          String identifier, OffsetDateTime requestedAt,
                                          OffsetDateTime issuedAt) {

    public CertificateDocumentMetadata {
        requireId(requestId);
        requireId(participationId);
        requireId(certificateId);
        Objects.requireNonNull(identifier, "identifier");
        Objects.requireNonNull(requestedAt, "requestedAt");
        Objects.requireNonNull(issuedAt, "issuedAt");
        if (identifier.isBlank() || identifier.codePointCount(0, identifier.length()) > 100) {
            throw new IllegalArgumentException("Invalid certificate identifier.");
        }
    }

    private static void requireId(long value) {
        if (value <= 0 || value > 9_999_999_999L) {
            throw new IllegalArgumentException("Invalid certificate metadata ID.");
        }
    }
}
