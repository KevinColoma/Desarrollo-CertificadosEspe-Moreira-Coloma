/**
 * Archivo: DirectorDemoController.java. Modulo: certificados.
 * API opt-in de panel y firma simulada H2; no admite identidad ni fecha del cliente.
 */
package ec.edu.espe.sigi.certificates.core.controller.administration;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@Profile("mock & director-demo-sandbox")
@RequestMapping(DirectorDemoController.PATH)
public final class DirectorDemoController {
    public static final String PATH="/api/v1.0/private/director";
    private final DirectorDemoService service;
    private final ObjectMapper json=JsonMapper.builder().disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION).build();
    public DirectorDemoController(DirectorDemoService service) { this.service=service; }
    @GetMapping("/dashboard") public ResponseEntity<Dashboard> dashboard() { return ok(service.dashboard()); }
    @GetMapping("/pending-signatures") public ResponseEntity<PendingPage> pending(
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ok(service.pending(page,size));
    }
    @PostMapping(value="/cases/{caseId}/requests/{requestId}/signature",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Signature> confirm(@PathVariable long caseId,@PathVariable long requestId,@RequestBody byte[] body) {
        Confirm input;
        try { input=json.readValue(body,Confirm.class); }
        catch(java.io.IOException ex) { throw new BusinessException("La confirmación solo admite el identificador entero de la revisión."); }
        return ok(service.confirm(caseId,requestId,input));
    }
    @GetMapping("/pending-signatures/{caseId}/requests/{requestId}")
    public ResponseEntity<PendingDetail> pendingDetail(@PathVariable long caseId, @PathVariable long requestId) {
        return ok(service.pendingDetail(caseId, requestId));
    }
    @GetMapping("/pending-signatures/{caseId}/requests/{requestId}/preview.pdf")
    public ResponseEntity<byte[]> preview(@PathVariable long caseId, @PathVariable long requestId) {
        byte[] bytes = service.preview(caseId, requestId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .contentLength(bytes.length).header("X-Content-Type-Options", "nosniff")
                .header("X-Certificate-Document-Mode", "preview")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename("vista-previa-firma-solicitud-" + requestId + ".pdf").build().toString())
                .body(bytes);
    }
    private <T> ResponseEntity<T> ok(T value) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value); }
    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<ApiErrorDTO> notFound() {
        return ResponseEntity.status(404).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Firma simulada", "No se encontró la solicitud externa.", List.of()));
    }
    @ExceptionHandler(PdfGenerationException.class)
    ResponseEntity<ApiErrorDTO> pdfFailure() {
        return ResponseEntity.status(503).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Firma simulada", "No se pudo generar la vista previa del certificado.", List.of()));
    }
    @ExceptionHandler(DirectorDemoService.Conflict.class)
    ResponseEntity<ApiErrorDTO> conflict(DirectorDemoService.Conflict ex) {
        return ResponseEntity.status(409).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Firma simulada",ex.getMessage(),List.of()));
    }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() {
        return ResponseEntity.status(403).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Firma simulada","No tienes permiso para esta operación.",List.of()));
    }
}
