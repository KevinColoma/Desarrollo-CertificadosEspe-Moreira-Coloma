/**
 * Archivo: CertificateNotificationDTO.java. Modulo: certificados.
 * Contrato de avisos derivados de solicitudes y firmas reales del laboratorio H2.
 */
package ec.edu.espe.sigi.certificates.core.dto.administration;

import java.time.LocalDateTime;
import java.util.List;

public final class CertificateNotificationDTO {
    private CertificateNotificationDTO() {}
    public enum Kind { PENDING_SIGNATURE, SIGNED_CERTIFICATE }
    public record Item(long requestId, long caseId, Kind kind, String message, LocalDateTime occurredAt) {}
    public record Inbox(List<Item> items, long total) {}
}
