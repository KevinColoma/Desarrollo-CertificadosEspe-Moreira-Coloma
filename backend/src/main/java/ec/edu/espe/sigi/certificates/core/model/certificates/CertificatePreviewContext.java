/**
 * Archivo: CertificatePreviewContext.java. Modulo: certificados.
 * Datos actuales de laboratorio para la composicion tecnica, no snapshot institucional.
 * Reutiliza el detalle autorizado; no incorpora logos, firmas o atributos inventados.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import java.util.Objects;

public record CertificatePreviewContext(String recipientName, ParticipationDetailResponseDTO participation,
                                        String department, CertificateSigner signer) {
    public CertificatePreviewContext {
        Objects.requireNonNull(participation, "participation");
        if (recipientName == null || recipientName.isBlank()) {
            throw new IllegalArgumentException("Preview recipient metadata is missing.");
        }
        if (department != null && department.isBlank()) department = null;
        if (department != null && department.codePointCount(0, department.length()) > 150) {
            throw new IllegalArgumentException("Invalid preview department.");
        }
    }

    public CertificatePreviewContext(String recipientName, ParticipationDetailResponseDTO participation) {
        this(recipientName, participation, null, null);
    }
}
