/**
 * Archivo: CertificateNotificationDTO.java. Modulo: certificados.
 * Contrato de la bandeja personal de notificaciones persistidas por accion.
 */
package ec.edu.espe.sigi.certificates.core.dto.administration;

import ec.edu.espe.sigi.certificates.core.model.notifications.NotificationCode;

import java.time.LocalDateTime;
import java.util.List;

public final class CertificateNotificationDTO {
    private CertificateNotificationDTO() {}

    public record Item(long id, NotificationCode kind, String title, String message, String route,
                       Long caseId, Long requestId, LocalDateTime occurredAt, boolean read) {}

    public record Inbox(List<Item> items, long total, long unread) {}
}
