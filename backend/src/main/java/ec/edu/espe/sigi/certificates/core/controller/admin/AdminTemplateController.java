/**
 * Archivo: AdminTemplateController.java. Modulo: certificados.
 * Endpoints del panel para consultar y actualizar la plantilla HTML del certificado.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.TemplateDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.CertificateTemplateService;
import ec.edu.espe.sigi.certificates.security.LocalAccessControl;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1.0/private/admin/templates")
public class AdminTemplateController {

    private final CertificateTemplateService service;

    public AdminTemplateController(CertificateTemplateService service) {
        this.service = service;
    }

    @GetMapping
    public List<TemplateDTO.Summary> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public TemplateDTO.Detail detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PutMapping("/{id}")
    public TemplateDTO.Detail update(@PathVariable long id, @RequestBody TemplateDTO.UpdateRequest request,
                                     HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.update(id, request, actor, http.getRemoteAddr());
    }
}
