/**
 * Archivo: CertificateTechnicalPdfController.java. Modulo: certificados.
 * Entrega PDF tecnico solo en el perfil sintetico opt-in, nunca como certificado oficial.
 * Identidad/titularidad en el servicio; no admite parametros de contenido o de archivo.
 */
package ec.edu.espe.sigi.certificates.core.controller.certificates;

import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateTechnicalPdfService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.*;

@RestController
@Profile("synthetic-pdf")
@ConditionalOnProperty(name = "sigi4c.demo.enabled", havingValue = "true")
@RequestMapping(ApiConstants.OWN_CERTIFICATE_REQUESTS)
@RequiredArgsConstructor
public class CertificateTechnicalPdfController {

    public static final String SUFFIX = "/{requestId}/technical-preview.pdf";
    private final CertificateTechnicalPdfService service;

    @ModelAttribute
    void sensitiveHeaders(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, private, max-age=0");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
        response.setHeader(HttpHeaders.EXPIRES, "0");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Certificate-Document-Mode", "synthetic-technical-preview");
    }

    @GetMapping(SUFFIX)
    public ResponseEntity<byte[]> download(@PathVariable("requestId") String requestId,
                                          @RequestParam MultiValueMap<String, String> parameters) {
        validateParameters(parameters, Set.of());
        long id = oracleId(requestId, "requestId");
        byte[] bytes = service.generate(id);
        String filename = "vista-previa-tecnica-solicitud-" + id + ".pdf";
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).contentLength(bytes.length)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(bytes);
    }

    // El advice global ya sanea los otros errores de validacion/titularidad.
    @ExceptionHandler(PdfGenerationException.class)
    ResponseEntity<Void> unavailable() {
        return ResponseEntity.status(503).build();
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Void> denied() {
        return ResponseEntity.status(403).build();
    }
}
