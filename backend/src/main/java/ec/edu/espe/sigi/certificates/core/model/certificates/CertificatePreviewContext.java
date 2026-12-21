/**
 * Archivo: CertificatePreviewContext.java. Modulo: certificados.
 * Datos actuales de laboratorio para la composicion tecnica v2, no snapshot institucional.
 * Reutiliza el detalle autorizado; no incorpora logos, firmas o atributos inventados.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import java.util.Objects;

public record CertificatePreviewContext(String recipientName, ParticipationDetailResponseDTO participation) {
    public CertificatePreviewContext {
        Objects.requireNonNull(participation, "participation");
        if (recipientName == null || recipientName.isBlank()) {
            throw new IllegalArgumentException("Preview recipient metadata is missing.");
        }
    }
}
