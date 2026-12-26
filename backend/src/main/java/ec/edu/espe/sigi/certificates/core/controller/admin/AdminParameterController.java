/**
 * Archivo: AdminParameterController.java. Modulo: certificados.
 * Endpoints para consultar y actualizar los parametros de flujo del sistema.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.ParameterDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.ParameterService;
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
@RequestMapping("/api/v1.0/private/admin/parameters")
public class AdminParameterController {

    private final ParameterService service;

    public AdminParameterController(ParameterService service) {
        this.service = service;
    }

    @GetMapping
    public List<ParameterDTO> list() {
        return service.list();
    }

    @PutMapping("/{key}")
    public ParameterDTO update(@PathVariable String key, @RequestBody ParameterDTO.UpdateRequest request,
                               HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.update(key, request == null ? null : request.value(), actor, http.getRemoteAddr());
    }
}
