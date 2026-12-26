/**
 * Archivo: GroupedCertificateDocument.java. Modulo: certificados.
 * Datos actuales autorizados para un unico documento sintetico con varios elementos.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import java.time.OffsetDateTime;
import java.util.List;

public record GroupedCertificateDocument(String identifier, String recipient, OffsetDateTime issuedAt,
                                         List<ParticipationDetailResponseDTO> items, String department,
                                         CertificateSigner signer) {
    public GroupedCertificateDocument {
        items = List.copyOf(items);
        if (items.isEmpty() || items.size() > 50) throw new IllegalArgumentException("Invalid document size.");
        if (department != null && department.isBlank()) department = null;
        if (department != null && department.codePointCount(0, department.length()) > 150) {
            throw new IllegalArgumentException("Invalid recipient department.");
        }
    }

    public GroupedCertificateDocument(String identifier, String recipient, OffsetDateTime issuedAt,
                                      List<ParticipationDetailResponseDTO> items) {
        this(identifier, recipient, issuedAt, items, null, null);
    }
}
