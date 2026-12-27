package ec.edu.espe.sigi.certificates.core.controller.reception;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.JsonParser;
import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
import java.net.URI;
import java.util.List;

@RestController
// Perfil no admitido por el host normal. Solo bean explicito de la demo H2.
@RequestMapping(ReceptionController.PATH)
public class ReceptionController {
    public static final String PATH = "/api/v1.0/private/reception";
    private final ReceptionService service;
    private final ObjectReader reader;
    public ReceptionController(ReceptionService service) {
        this.service = service;
        reader = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .addModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS).build()
                .readerFor(Create.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .without(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    }
    @GetMapping("/applicants")
    public ResponseEntity<List<ApplicantCandidate>> searchApplicants(@RequestParam String q) {
        return ok(service.searchApplicants(q));
    }
    @GetMapping("/applicant")
    public ResponseEntity<Applicant> applicant(@RequestParam String identification) {
        return ok(service.applicant(identification));
    }
    @PostMapping(value = "/cases", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Detail> register(@RequestHeader("Idempotency-Key") String key, @RequestBody byte[] body) {
        Create input;
        try { input = reader.readValue(body); }
        catch (java.io.IOException exception) { throw new BusinessException("El formato del registro no es válido."); }
        var result = service.register(key(key), input);
        return ResponseEntity.status(result.created() ? 201 : 200)
                .location(URI.create(PATH + "/cases/" + result.detail().caseId()))
                .cacheControl(CacheControl.noStore()).body(result.detail());
    }
    @GetMapping("/cases/{caseId}")
    public ResponseEntity<Detail> detail(@PathVariable long caseId, @RequestHeader("Idempotency-Key") String key) {
        return ok(service.detail(caseId, key(key)));
    }
    private UUID key(String value) {
        try {
            var uuid = UUID.fromString(value);
            if (!uuid.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException();
            return uuid;
        } catch (IllegalArgumentException exception) { throw new BusinessException("La clave de reintento no es válida."); }
    }
    private <T> ResponseEntity<T> ok(T body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
    @ExceptionHandler(ReceptionService.Conflict.class)
    ResponseEntity<ApiErrorDTO> conflict(ReceptionService.Conflict exception) { return error(409, exception.getMessage()); }
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() { return error(403, "No tienes permiso para registrar o consultar esta recepción."); }
    @ExceptionHandler({org.springframework.web.bind.MissingRequestHeaderException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiErrorDTO> invalid() { return error(400, "Faltan datos válidos para consultar el registro."); }
    private ResponseEntity<ApiErrorDTO> error(int status, String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Analista", message, List.of()));
    }
}
