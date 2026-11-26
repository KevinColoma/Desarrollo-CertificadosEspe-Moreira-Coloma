/**
 * Archivo: CertificateController.java.
 * Modulo: certificados.
 * Que hace: expone el CRUD minimo de certificados.
 * Descripcion: sirve como prueba de integracion entre frontend, API y Oracle.
 */
package ec.edu.espe.sigi.certificates.core.controller.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateRequestDTO;
import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateResponseDTO;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


@RestController
@Profile("template-demo")
@RequestMapping(ApiConstants.API_V1 + ApiConstants.PRIVATE + "/certificates")
@RequiredArgsConstructor
public class CertificateController {

    private final CertificateService service;

    @GetMapping
    public ResponseEntity<List<CertificateResponseDTO>> findAll() {
        return ResponseEntity.ok(service.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<CertificateResponseDTO> findById(@PathVariable Long id) {
        return ResponseEntity.ok(service.findById(id));
    }

    @PostMapping
    public ResponseEntity<CertificateResponseDTO> create(
            @Valid @RequestBody CertificateRequestDTO requestDTO) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(requestDTO));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CertificateResponseDTO> update(
            @PathVariable Long id,
            @Valid @RequestBody CertificateRequestDTO requestDTO) {
        return ResponseEntity.ok(service.update(id, requestDTO));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
