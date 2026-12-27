/**
 * Archivo: AuditService.java. Modulo: certificados.
 * Registra eventos de auditoria sin interrumpir la operacion de negocio ante fallos del registro.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AuditDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.admin.AuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final int MAX_DETAIL = 1000;

    private final AuditRepository repository;
    private final Clock clock;

    public AuditService(AuditRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public void writeEvent(String username, Long personId, String action, String entity, String entityId,
                       String detail, String ip) {
        try {
            String safeDetail = detail != null && detail.length() > MAX_DETAIL ? detail.substring(0, MAX_DETAIL) : detail;
            repository.insert(LocalDateTime.now(clock.withZone(ZONE)), truncate(username, 60), personId,
                    truncate(action, 80), truncate(entity, 60), truncate(entityId, 100), safeDetail, truncate(ip, 45));
        } catch (RuntimeException failure) {
            log.warn("Audit event could not be stored: {}", action, failure);
        }
    }

    public AuditDTO.Page search(String action, String username, int page, int size) {
        return search(action, username, null, null, page, size);
    }

    public AuditDTO.Page search(String action, String username, LocalDate from, LocalDate to, int page, int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException("La fecha inicial no puede ser posterior a la fecha final.");
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        long total = repository.count(action, username, from, to);
        var items = repository.search(action, username, from, to, safePage * safeSize, safeSize);
        long pages = total / safeSize + (total % safeSize == 0 ? 0 : 1);
        return new AuditDTO.Page(items, safePage, safeSize, total, pages);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
