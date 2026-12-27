/**
 * Archivo: MyCertificateController.java. Modulo: certificados.
 * Endpoints paginados y filtrables del historial de certificados propios del titular.
 */
package ec.edu.espe.sigi.certificates.core.controller.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.MyCertificateDTO;
import ec.edu.espe.sigi.certificates.core.service.certificates.MyCertificateService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1.0/private/me/certificates")
public class MyCertificateController {

    private final MyCertificateService service;

    public MyCertificateController(MyCertificateService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<MyCertificateDTO.Page> list(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "10") int size,
                                         @RequestParam(required = false) String kind,
                                         @RequestParam(required = false) String q,
                                         @RequestParam(required = false) Integer year) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.list(page, size, kind, q, year));
    }
}
