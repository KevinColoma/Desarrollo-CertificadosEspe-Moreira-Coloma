/**
 * Archivo: AdminAuditController.java. Modulo: certificados.
 * Consulta paginada de la auditoria del modulo con filtros por accion, usuario y fechas.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AuditDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.AuditService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1.0/private/admin/audit")
public class AdminAuditController {

    private final AuditService service;

    public AdminAuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping
    public AuditDTO.Page search(@RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "20") int size,
                                @RequestParam(required = false) String action,
                                @RequestParam(required = false) String username,
                                @RequestParam(required = false)
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                @RequestParam(required = false)
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.search(action, username, from, to, page, size);
    }
}
