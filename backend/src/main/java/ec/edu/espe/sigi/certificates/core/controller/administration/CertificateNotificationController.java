/**
 * Archivo: CertificateNotificationController.java. Modulo: certificados.
 * API de avisos personales; la identidad y el destinatario salen de la sesion, nunca del cliente.
 */
package ec.edu.espe.sigi.certificates.core.controller.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.CertificateNotificationDTO.Inbox;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(CertificateNotificationController.PATH)
public final class CertificateNotificationController {
    public static final String PATH = "/api/v1.0/private/certificate-notifications";
    private final CertificateNotificationService service;

    public CertificateNotificationController(CertificateNotificationService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<Inbox> inbox() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.inbox());
    }

    @PostMapping("/{notificationId}/read")
    public ResponseEntity<Void> read(@PathVariable long notificationId) {
        service.markRead(notificationId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/read-all")
    public ResponseEntity<Void> readAll() {
        service.markAllRead();
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() {
        return ResponseEntity.status(403).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Notificaciones", "No tienes permiso para consultar estos avisos.",
                        List.of()));
    }
}
