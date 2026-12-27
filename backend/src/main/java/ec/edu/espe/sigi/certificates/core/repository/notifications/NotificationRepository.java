/**
 * Archivo: NotificationRepository.java. Modulo: certificados.
 * Puerto de persistencia y consulta de notificaciones personales.
 */
package ec.edu.espe.sigi.certificates.core.repository.notifications;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository {
    record Recipient(long personId, String fullName) {}

    record Row(long id, String code, String title, String message, String route, Long caseId, Long requestId,
               LocalDateTime createdAt, boolean read) {}

    List<Recipient> recipientsByPermission(String permissionCode, long excludePersonId);

    boolean insert(long personId, String code, String title, String message, Long caseId, Long requestId,
                   String entity, String entityId, String route, String idempotencyKey, LocalDateTime createdAt);

    List<Row> findInbox(long personId);

    long countAll(long personId);

    long countUnread(long personId);

    boolean markRead(long personId, long notificationId);

    int markAllRead(long personId);
}
