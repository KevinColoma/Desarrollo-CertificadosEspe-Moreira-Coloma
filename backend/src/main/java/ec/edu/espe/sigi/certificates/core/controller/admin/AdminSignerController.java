/**
 * Archivo: AdminSignerController.java. Modulo: certificados.
 * Endpoints del panel para listar, registrar y finalizar directores firmantes.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.service.administration.SignerService;
import ec.edu.espe.sigi.certificates.security.LocalAccessControl;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1.0/private/admin/signers")
public class AdminSignerController {

    private final SignerService service;

    public AdminSignerController(SignerService service) {
        this.service = service;
    }

    @GetMapping
    public List<SignerDTO.Summary> list() {
        return service.list();
    }

    @GetMapping("/persons")
    public List<SignerDTO.PersonOption> persons(@RequestParam(required = false) String q) {
        return service.searchPersons(q);
    }

    @PostMapping
    public ResponseEntity<SignerDTO.Summary> create(@RequestBody SignerDTO.CreateRequest request,
                                                    HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(request, actor, http.getRemoteAddr()));
    }

    @PutMapping("/{id}")
    public SignerDTO.Summary update(@PathVariable long id, @RequestBody SignerDTO.UpdateRequest request,
                                    HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.update(id, request, actor, http.getRemoteAddr());
    }

    @PostMapping("/{id}/deactivate")
    public SignerDTO.Summary deactivate(@PathVariable long id, HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.deactivate(id, actor, http.getRemoteAddr());
    }
}
