package ec.edu.espe.sigi.certificates.core.controller.administration;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseService;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Set;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.validateParameters;

@RestController
@RequestMapping(AdministrativeCaseController.PATH)
public class AdministrativeCaseController {
    public static final String PATH="/api/v1.0/private/administrative-cases";
    private final AdministrativeCaseService service;
    private final ObjectMapper json=JsonMapper.builder().disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).build();
    public AdministrativeCaseController(AdministrativeCaseService service) { this.service=service; }
    @GetMapping
    public ResponseEntity<Page> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
                                    @RequestParam MultiValueMap<String,String> params) {
        validateParameters(params,Set.of("page","size","q","state","analystId","from","to"));
        String q = trimToNull(params.getFirst("q"));
        if (q != null && q.length() > 120) throw new BusinessException("La búsqueda admite hasta 120 caracteres.");
        String state = trimToNull(params.getFirst("state"));
        if (state != null && !Set.of("RECIBIDO","ASIGNADO","EN_REVISION","CERRADO").contains(state)) {
            throw new BusinessException("El estado del filtro no es válido.");
        }
        Long analystId = null;
        String rawAnalyst = trimToNull(params.getFirst("analystId"));
        if (rawAnalyst != null) {
            if (!rawAnalyst.matches("\\d{1,10}")) throw new BusinessException("El analista del filtro no es válido.");
            analystId = Long.parseLong(rawAnalyst);
            if (analystId <= 0) throw new BusinessException("El analista del filtro no es válido.");
        }
        java.time.LocalDate from = parseDate(params.getFirst("from"));
        java.time.LocalDate to = parseDate(params.getFirst("to"));
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException("La fecha inicial no puede ser posterior a la fecha final.");
        }
        return ok(service.list(page,size,new CaseFilter(q, state, analystId, from, to)));
    }
    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
    private static java.time.LocalDate parseDate(String value) {
        String text = trimToNull(value);
        if (text == null) return null;
        try {
            return java.time.LocalDate.parse(text);
        } catch (java.time.format.DateTimeParseException invalid) {
            throw new BusinessException("La fecha del filtro no es válida.");
        }
    }
    @GetMapping("/analysts")
    public ResponseEntity<List<Analyst>> analysts() { return ok(service.analysts()); }
    @GetMapping("/{caseId}")
    public ResponseEntity<Detail> detail(@PathVariable long caseId) { return ok(service.detail(caseId)); }
    @PostMapping(value="/{caseId}/assignment",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Detail> assign(@PathVariable long caseId,@RequestBody byte[] body) {
        Assignment input;
        try { input=json.readValue(body,Assignment.class); }
        catch(java.io.IOException exception) { throw new BusinessException("Envía únicamente el identificador entero del analista."); }
        if(input==null) throw new BusinessException("Selecciona un analista.");
        return ok(service.assign(caseId,input.analystId()));
    }
    @PostMapping(value="/{caseId}/start-attention",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Detail> start(@PathVariable long caseId,@RequestBody byte[] body) {
        try {
            var input=json.readTree(body);
            if(input==null || !input.isObject() || !input.isEmpty()) throw new java.io.IOException();
        } catch(java.io.IOException exception) { throw new BusinessException("Iniciar atención no admite responsables, estados o fechas del cliente."); }
        return ok(service.start(caseId));
    }
    private <T> ResponseEntity<T> ok(T body) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body); }
    @ExceptionHandler(AdministrativeCaseService.Conflict.class)
    ResponseEntity<ApiErrorDTO> conflict(AdministrativeCaseService.Conflict ex) { return error(409,ex.getMessage()); }
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() { return error(403,"No tienes permiso para esta operación administrativa."); }
    @ExceptionHandler({org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    ResponseEntity<ApiErrorDTO> invalid() { return error(400,"La petición administrativa no es válida."); }
    private ResponseEntity<ApiErrorDTO> error(int code,String message) {
        return ResponseEntity.status(code).cacheControl(CacheControl.noStore()).body(new ApiErrorDTO("Casos administrativos",message,List.of()));
    }
}
