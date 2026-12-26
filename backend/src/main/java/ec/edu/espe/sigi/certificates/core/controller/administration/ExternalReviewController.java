package ec.edu.espe.sigi.certificates.core.controller.administration;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.exception.*;
import ec.edu.espe.sigi.certificates.core.service.administration.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@Profile("mock & external-review-sandbox") // No admitido por el host normal; bean solo explicito H2.
@RequestMapping(ExternalReviewController.PATH)
public class ExternalReviewController {
    public static final String PATH=AdministrativeCaseController.PATH+"/{caseId}/requests/{requestId}";
    private final ExternalReviewService service;
    private final ExternalCertificatePdfService pdf;
    private final ObjectReader json=JsonMapper.builder().disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                    DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .withCoercionConfig(com.fasterxml.jackson.databind.type.LogicalType.Textual, config -> config
                    .setCoercion(com.fasterxml.jackson.databind.cfg.CoercionInputShape.Integer,com.fasterxml.jackson.databind.cfg.CoercionAction.Fail)
                    .setCoercion(com.fasterxml.jackson.databind.cfg.CoercionInputShape.Float,com.fasterxml.jackson.databind.cfg.CoercionAction.Fail)
                    .setCoercion(com.fasterxml.jackson.databind.cfg.CoercionInputShape.Boolean,com.fasterxml.jackson.databind.cfg.CoercionAction.Fail))
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).build().readerFor(Decision.class);
    public ExternalReviewController(ExternalReviewService service,ExternalCertificatePdfService pdf) {
        this.service=service; this.pdf=pdf;
    }
    @GetMapping("/reviews")
    public ResponseEntity<History> history(@PathVariable long caseId,@PathVariable long requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.history(caseId,requestId));
    }
    @PostMapping(value="/reviews",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<History> decide(@PathVariable long caseId,@PathVariable long requestId,@RequestBody byte[] body) {
        Decision input;
        try { input=json.readValue(body); }
        catch(java.io.IOException exception) { throw new BusinessException("Envía únicamente resolución y motivo válidos."); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.decide(caseId,requestId,input));
    }
    @GetMapping("/certificate-preview.pdf")
    public ResponseEntity<byte[]> preview(@PathVariable long caseId,@PathVariable long requestId) {
        byte[] bytes=pdf.preview(caseId,requestId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF).contentLength(bytes.length)
                .header("X-Content-Type-Options","nosniff").header("X-Certificate-Document-Mode","preview")
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.inline()
                        .filename("vista-previa-certificado-solicitud-"+requestId+".pdf").build().toString()).body(bytes);
    }
    @GetMapping("/certificate.pdf")
    public ResponseEntity<byte[]> download(@PathVariable long caseId,@PathVariable long requestId) {
        byte[] bytes=pdf.generate(caseId,requestId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF).contentLength(bytes.length)
                .header("X-Content-Type-Options","nosniff").header("X-Certificate-Document-Mode","synthetic-technical-preview")
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                        .filename("certificado-demostracion-solicitud-"+requestId+".pdf").build().toString()).body(bytes);
    }
    @ExceptionHandler(ExternalReviewService.Conflict.class)
    ResponseEntity<ApiErrorDTO> conflict(ExternalReviewService.Conflict ex) { return error(409,ex.getMessage()); }
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() { return error(403,"No tienes permiso sobre esta solicitud."); }
    @ExceptionHandler(PdfGenerationException.class)
    ResponseEntity<ApiErrorDTO> pdfFailure() { return error(503,"No se pudo generar el PDF. La emisión confirmada se conserva; puedes reintentar la descarga."); }
    @ExceptionHandler({org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    ResponseEntity<ApiErrorDTO> invalid() { return error(400,"La petición de revisión no es válida."); }
    private ResponseEntity<ApiErrorDTO> error(int status,String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(new ApiErrorDTO("Revisión administrativa",message,List.of()));
    }
}
