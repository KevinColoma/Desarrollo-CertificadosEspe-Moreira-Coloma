/**
 * Archivo: ParticipationController.java. Modulo: certificados.
 * Expone el listado y el detalle del portafolio propio en el perfil local.
 */
package ec.edu.espe.sigi.certificates.core.controller.research;

import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationPageResponseDTO;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("mock")
@RequiredArgsConstructor
@RequestMapping(ApiConstants.OWN_PARTICIPATIONS)
public class ParticipationController {

    private final ParticipationQueryService service;

    @GetMapping
    public ResponseEntity<ParticipationPageResponseDTO> list(@RequestParam MultiValueMap<String, String> parameters) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.list(ParticipationRequestParameters.search(parameters)));
    }

    @GetMapping(ApiConstants.PARTICIPATION_DETAIL)
    public ResponseEntity<ParticipationDetailResponseDTO> detail(@PathVariable("participationId") String participationId,
                                                                  @RequestParam MultiValueMap<String, String> parameters) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.detail(ParticipationRequestParameters.participationId(participationId, parameters)));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiErrorDTO> denied() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Acceso denegado", "No tiene permiso para consultar el portafolio.", List.of()));
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, TransientDataAccessResourceException.class,
            QueryTimeoutException.class, CannotCreateTransactionException.class})
    ResponseEntity<ApiErrorDTO> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                .body(new ApiErrorDTO("Servicio no disponible", "No se pudo consultar el portafolio.", List.of()));
    }
}
