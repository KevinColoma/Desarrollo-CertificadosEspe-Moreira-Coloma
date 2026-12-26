/**
 * Archivo: AuditDTO.java. Modulo: certificados.
 * Contratos de lectura del registro de auditoria del modulo.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDateTime;
import java.util.List;

public final class AuditDTO {

    private AuditDTO() {
    }

    public record Entry(long id, LocalDateTime date, String username, Long personId, String action,
                        String entity, String entityId, String detail, String ip) {
    }

    public record Page(List<Entry> items, int page, int size, long totalElements, long totalPages) {
    }
}
