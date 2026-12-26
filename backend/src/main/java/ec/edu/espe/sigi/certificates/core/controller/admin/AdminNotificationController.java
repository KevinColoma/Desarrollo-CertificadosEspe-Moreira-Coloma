/**
 * Archivo: AdminNotificationController.java. Modulo: certificados.
 * Bandeja administrativa de notificaciones derivadas de firmas y pendientes.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminNotificationDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.AdminNotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1.0/private/admin/notifications")
public class AdminNotificationController {

    private final AdminNotificationService service;

    public AdminNotificationController(AdminNotificationService service) {
        this.service = service;
    }

    @GetMapping
    public AdminNotificationDTO.Overview overview() {
        return service.overview();
    }
}
