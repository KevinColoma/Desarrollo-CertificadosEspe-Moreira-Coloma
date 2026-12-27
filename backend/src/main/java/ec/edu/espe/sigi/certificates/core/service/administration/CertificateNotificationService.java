/**
 * Archivo: CertificateNotificationService.java. Modulo: certificados.
 * Bandeja personal de notificaciones para cualquier usuario autenticado.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.CertificateNotificationDTO.Inbox;
import ec.edu.espe.sigi.certificates.core.service.notifications.NotificationService;
import ec.edu.espe.sigi.certificates.security.LocalAccessControl;

import java.util.List;
import java.util.function.BooleanSupplier;

public final class CertificateNotificationService {
    private final NotificationService notifications;
    private final BooleanSupplier enabled;

    public CertificateNotificationService(NotificationService notifications, BooleanSupplier enabled) {
        this.notifications = notifications;
        this.enabled = enabled;
    }

    public Inbox inbox() {
        long personId = LocalAccessControl.current().personId();
        if (!enabled.getAsBoolean()) {
            return new Inbox(List.of(), 0, 0);
        }
        return notifications.inbox(personId);
    }

    public void markRead(long notificationId) {
        long personId = LocalAccessControl.current().personId();
        if (!enabled.getAsBoolean()) {
            return;
        }
        notifications.markRead(personId, notificationId);
    }

    public void markAllRead() {
        long personId = LocalAccessControl.current().personId();
        if (enabled.getAsBoolean()) {
            notifications.markAllRead(personId);
        }
    }
}
