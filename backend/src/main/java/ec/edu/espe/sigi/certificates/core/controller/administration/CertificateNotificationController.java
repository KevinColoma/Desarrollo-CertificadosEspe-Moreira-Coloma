/**
 * Archivo: CertificateNotificationController.java. Modulo: certificados.
 * API de avisos internos opt-in H2; nunca acepta identidad o rol del cliente.
 */
package ec.edu.espe.sigi.certificates.core.controller.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.CertificateNotificationDTO.Inbox;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@Profile("mock & synthetic-pdf")
@RequestMapping(CertificateNotificationController.PATH)
public final class CertificateNotificationController {
    public static final String PATH="/api/v1.0/private/certificate-notifications";
    private final CertificateNotificationService service;
    public CertificateNotificationController(CertificateNotificationService service) { this.service=service; }
    @GetMapping public ResponseEntity<Inbox> inbox() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.inbox());
    }
    @PostMapping("/{requestId}/read") public ResponseEntity<Void> read(@PathVariable long requestId) {
        service.markRead(requestId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() {
        return ResponseEntity.status(403).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Notificaciones","No tienes permiso para consultar estos avisos.",List.of()));
    }
}
