/**
 * Archivo: AdminNotificationDTO.java. Modulo: certificados.
 * Contratos de la bandeja administrativa de notificaciones y firmas confirmadas.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDateTime;
import java.util.List;

public final class AdminNotificationDTO {

    private AdminNotificationDTO() {
    }

    public record Notice(long requestId, long caseId, String applicantName, String analystName,
                         String identifier, LocalDateTime confirmedAt, boolean readByAnalyst) {
    }

    public record Overview(long totalSigned, long unreadNotices, long pendingSignatures, List<Notice> notices) {
    }
}
