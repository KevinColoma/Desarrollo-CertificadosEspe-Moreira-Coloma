/**
 * Archivo: AdminOverviewController.java. Modulo: certificados.
 * Endpoint del resumen administrativo con KPIs y configuracion vigente del sistema.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.OverviewDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.AdminOverviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1.0/private/admin/overview")
public class AdminOverviewController {

    private final AdminOverviewService service;

    public AdminOverviewController(AdminOverviewService service) {
        this.service = service;
    }

    @GetMapping
    public OverviewDTO overview() {
        return service.overview();
    }
}
