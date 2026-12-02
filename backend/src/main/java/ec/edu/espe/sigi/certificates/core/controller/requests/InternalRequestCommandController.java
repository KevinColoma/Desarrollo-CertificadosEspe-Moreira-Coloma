/**
 * Archivo: InternalRequestCommandController.java. Modulo: certificados.
 * Adapta el contrato de alta, disponible solo con el ensamblaje explicito de pruebas.
 */
package ec.edu.espe.sigi.certificates.core.controller.requests;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestCreateRequestDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ExternalRequestConflictException;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.TransactionException;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Set;

import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.oracleId;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.validateParameters;

@RestController
// El guard del host no admite este perfil combinado. La prueba importa el bean explicitamente.
@Profile("mock & internal-request-sandbox")
@RequestMapping(ApiConstants.OWN_CERTIFICATE_REQUESTS)
public class InternalRequestCommandController {

    private final InternalRequestCommandService service;
    private final ObjectReader json;

    public InternalRequestCommandController(InternalRequestCommandService service, ObjectMapper mapper) {
        this.service = service;
        json = mapper.readerFor(JsonNode.class).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    }

    @PostMapping
    public ResponseEntity<InternalRequestResponseDTO> register(@RequestBody byte[] body,
                                                                @RequestHeader HttpHeaders headers,
                                                                @RequestParam MultiValueMap<String, String> parameters) {
        validateParameters(parameters, Set.of());
        if (!MediaType.APPLICATION_JSON.includes(headers.getContentType())) {
            throw new BusinessException("Envía únicamente un participationId en formato JSON.");
        }
        var result = service.register(parse(body).participationId());
        if (result.created()) {
            var location = URI.create(ApiConstants.OWN_CERTIFICATE_REQUESTS + "/" + result.request().requestId());
            return ResponseEntity.created(location).cacheControl(CacheControl.noStore()).body(result.request());
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result.request());
    }

    private InternalRequestCreateRequestDTO parse(byte[] body) {
        JsonNode payload;
        try {
            payload = json.readValue(body);
        } catch (IOException exception) {
            throw new BusinessException("El cuerpo de la solicitud no es válido.");
        }
        if (!payload.isObject() || payload.size() != 1 || !payload.path("participationId").isIntegralNumber()) {
            throw new BusinessException("El cuerpo debe contener únicamente un participationId entero.");
        }
        return new InternalRequestCreateRequestDTO(oracleId(payload.get("participationId").asText(), "participationId"));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, InvalidMediaTypeException.class})
    ResponseEntity<ApiErrorDTO> invalidBody() {
        return error(HttpStatus.BAD_REQUEST, "Petición inválida", "Envía únicamente un participationId en formato JSON.");
    }

    @ExceptionHandler(ExternalRequestConflictException.class)
    ResponseEntity<ApiErrorDTO> conflict() {
        return error(HttpStatus.CONFLICT, "Conflicto", "Ya existe una solicitud por otra vía para esta participación.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() {
        return error(HttpStatus.FORBIDDEN, "Acceso denegado", "No tiene permiso para registrar solicitudes.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiErrorDTO> integrityFailure() {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", "No se pudo registrar la solicitud.");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<ApiErrorDTO> unavailable() {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible", "No se pudo confirmar la solicitud.");
    }

    private static ResponseEntity<ApiErrorDTO> error(HttpStatus status, String title, String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO(title, message, List.of()));
    }
}
