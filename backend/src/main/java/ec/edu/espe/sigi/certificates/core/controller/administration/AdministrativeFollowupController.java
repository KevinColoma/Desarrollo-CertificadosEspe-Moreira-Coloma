package ec.edu.espe.sigi.certificates.core.controller.administration;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.Detail;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@Profile("mock & administrative-followup-sandbox")
@RequestMapping(AdministrativeCaseController.PATH)
public class AdministrativeFollowupController {
    public static final String CLARIFICATION="/{caseId}/requests/{requestId}/clarification";
    public static final String CLOSE="/{caseId}/close";
    private final AdministrativeFollowupService service;
    private final ObjectMapper json=JsonMapper.builder().disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .withCoercionConfig(com.fasterxml.jackson.databind.type.LogicalType.Textual,c -> c
                    .setCoercion(com.fasterxml.jackson.databind.cfg.CoercionInputShape.Integer,com.fasterxml.jackson.databind.cfg.CoercionAction.Fail)
                    .setCoercion(com.fasterxml.jackson.databind.cfg.CoercionInputShape.Float,com.fasterxml.jackson.databind.cfg.CoercionAction.Fail)
                    .setCoercion(com.fasterxml.jackson.databind.cfg.CoercionInputShape.Boolean,com.fasterxml.jackson.databind.cfg.CoercionAction.Fail))
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).build();
    public AdministrativeFollowupController(AdministrativeFollowupService service) { this.service=service; }
    @GetMapping(CLARIFICATION)
    public ResponseEntity<ClarificationContext> context(@PathVariable long caseId,@PathVariable long requestId) {
        return ok(service.clarification(caseId,requestId));
    }
    @PostMapping(value=CLARIFICATION,consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ClarificationContext> clarify(@PathVariable long caseId,@PathVariable long requestId,
            @RequestHeader("Idempotency-Key") String value,@RequestBody byte[] body) {
        UUID key; ClarificationInput input;
        try {
            key=UUID.fromString(value); if(!key.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException();
            input=json.readValue(body,ClarificationInput.class);
        } catch(java.io.IOException | IllegalArgumentException ex) { throw new BusinessException("La referencia, resumen, revisión o clave de reintento no son válidos."); }
        return ok(service.clarify(caseId,requestId,key,input));
    }
    @PostMapping(value=CLOSE,consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Detail> close(@PathVariable long caseId,@RequestBody byte[] body) {
        try { var value=json.readTree(body); if(value==null || !value.isObject() || !value.isEmpty()) throw new java.io.IOException(); }
        catch(java.io.IOException ex) { throw new BusinessException("Cerrar caso no admite estados, responsables ni fechas del cliente."); }
        return ok(service.close(caseId));
    }
    private <T> ResponseEntity<T> ok(T value) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value); }
    @ExceptionHandler(AdministrativeFollowupService.Conflict.class)
    ResponseEntity<ApiErrorDTO> conflict(AdministrativeFollowupService.Conflict ex) { return error(409,ex.getMessage()); }
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() { return error(403,"No tienes permiso para esta operación."); }
    @ExceptionHandler({org.springframework.web.bind.MissingRequestHeaderException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    ResponseEntity<ApiErrorDTO> invalid() { return error(400,"La petición administrativa no es válida."); }
    private ResponseEntity<ApiErrorDTO> error(int code,String message) {
        return ResponseEntity.status(code).cacheControl(CacheControl.noStore()).body(new ApiErrorDTO("Seguimiento administrativo",message,List.of()));
    }
}
