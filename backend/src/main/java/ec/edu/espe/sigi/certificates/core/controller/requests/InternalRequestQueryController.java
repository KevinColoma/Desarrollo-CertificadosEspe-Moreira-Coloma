/**
 * Archivo: InternalRequestQueryController.java. Modulo: certificados.
 * Publica el seguimiento de solicitudes internas propias en el piloto local.
 */
package ec.edu.espe.sigi.certificates.core.controller.requests;

import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestPageResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.oracleId;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.invalid;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.page;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.size;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.validateParameters;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiConstants.OWN_CERTIFICATE_REQUESTS)
public class InternalRequestQueryController {

    private static final String PARTICIPATION_ID_PARAM = "participationId";
    private static final String ISSUED_ONLY_PARAM = "issuedOnly";
    private static final Set<String> LIST_PARAMETERS = Set.of(PARTICIPATION_ID_PARAM, "page", "size", ISSUED_ONLY_PARAM);

    private final InternalRequestQueryService service;

    @GetMapping
    public ResponseEntity<InternalRequestPageResponseDTO> list(@RequestParam MultiValueMap<String, String> parameters) {
        validateParameters(parameters, LIST_PARAMETERS);
        String filter = parameters.getFirst(PARTICIPATION_ID_PARAM);
        Long participationId = filter == null ? null : oracleId(filter, PARTICIPATION_ID_PARAM);
        String issuedOnly = parameters.getFirst(ISSUED_ONLY_PARAM);
        if (issuedOnly != null && !issuedOnly.equals("true") && !issuedOnly.equals("false")) {
            throw invalid(ISSUED_ONLY_PARAM);
        }
        var search = new InternalRequestSearch(participationId, page(parameters), size(parameters),
                "true".equals(issuedOnly));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(search));
    }

    @GetMapping(ApiConstants.CERTIFICATE_REQUEST_DETAIL)
    public ResponseEntity<InternalRequestResponseDTO> detail(@PathVariable("requestId") String requestId,
                                                            @RequestParam MultiValueMap<String, String> parameters) {
        validateParameters(parameters, Set.of());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.detail(oracleId(requestId, "requestId")));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Acceso denegado", "No tiene permiso para consultar las solicitudes.", List.of()));
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, TransientDataAccessResourceException.class,
            QueryTimeoutException.class, CannotCreateTransactionException.class})
    ResponseEntity<ApiErrorDTO> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Servicio no disponible", "No se pudieron consultar las solicitudes.", List.of()));
    }
}
