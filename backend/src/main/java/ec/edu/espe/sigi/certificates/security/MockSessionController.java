/**
 * Archivo: MockSessionController.java. Modulo: certificados.
 * Inicia sesiones locales con un alias aprobado y entrega el token CSRF.
 */
package ec.edu.espe.sigi.certificates.security;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("mock")
@RequiredArgsConstructor
public class MockSessionController {

    private static final String MOCK_PATH = ApiConstants.API_V1 + "/dev/mock";
    public static final String CSRF_PATH = MOCK_PATH + "/csrf";
    public static final String SESSION_PATH = MOCK_PATH + "/session";

    private final MockIdentityService identities;

    @GetMapping(CSRF_PATH)
    ResponseEntity<CsrfResponse> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CsrfResponse(csrfToken.getHeaderName(), csrfToken.getToken()));
    }

    @PostMapping(SESSION_PATH)
    ResponseEntity<Void> login(@Valid @RequestBody LoginRequest login, HttpServletRequest request) {
        try {
            var identity = identities.resolve(login.alias());
            var previous = request.getSession(false);
            if (identity.isEmpty() || previous == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }

            // Descarta el identificador anterior y el token CSRF vinculado a el.
            try {
                previous.invalidate();
            } catch (IllegalStateException expired) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }
            var principal = identity.get();
            request.getSession(true).setAttribute(MockIdentityService.SESSION_ATTRIBUTE,
                    new MockIdentityService.Selection(principal.alias(), principal.personId()));
            return ResponseEntity.noContent().build();
        } catch (DataAccessException | TransactionException exception) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Void> invalidBody() {
        return ResponseEntity.badRequest().build();
    }

    public record LoginRequest(@NotBlank @Pattern(regexp = MockIdentityCatalog.ALIAS_PATTERN) String alias) {

        @JsonAnySetter
        public void rejectUnexpectedField(String name, Object value) {
            throw new IllegalArgumentException("Only the demonstration alias is accepted.");
        }
    }

    record CsrfResponse(String headerName, String token) {
    }
}
