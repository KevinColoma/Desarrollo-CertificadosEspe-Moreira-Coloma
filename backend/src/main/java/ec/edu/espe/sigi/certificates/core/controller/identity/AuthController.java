/**
 * Archivo: AuthController.java. Modulo: certificados.
 * Inicia y cierra sesiones locales con credenciales, CSRF y cambio obligatorio de clave.
 */
package ec.edu.espe.sigi.certificates.core.controller.identity;

import ec.edu.espe.sigi.certificates.core.dto.error.ApiErrorDTO;
import ec.edu.espe.sigi.certificates.core.dto.identity.ChangePasswordRequestDTO;
import ec.edu.espe.sigi.certificates.core.dto.identity.CsrfResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.identity.LoginRequestDTO;
import ec.edu.espe.sigi.certificates.security.AuthFailureException;
import ec.edu.espe.sigi.certificates.security.LocalAuthService;
import ec.edu.espe.sigi.certificates.security.LocalPrincipal;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiConstants.API_V1 + "/auth")
@RequiredArgsConstructor
public class AuthController {

    public static final String CSRF_PATH = ApiConstants.API_V1 + "/auth/csrf";
    public static final String LOGIN_PATH = ApiConstants.API_V1 + "/auth/login";
    public static final String PASSWORD_PATH = ApiConstants.API_V1 + "/auth/password";
    public static final String SESSION_PATH = ApiConstants.API_V1 + "/auth/session";

    private final LocalAuthService authService;

    @GetMapping("/csrf")
    public ResponseEntity<CsrfResponseDTO> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CsrfResponseDTO(csrfToken.getHeaderName(), csrfToken.getToken()));
    }

    @PostMapping("/login")
    public ResponseEntity<Void> login(@Valid @RequestBody LoginRequestDTO login, HttpServletRequest request) {
        var previous = request.getSession(false);
        if (previous == null) {
            throw new AuthFailureException(HttpStatus.UNAUTHORIZED, "La sesión no está preparada. Recarga la página.");
        }
        var principal = authService.authenticate(login.username(), login.password(), request.getRemoteAddr());
        try {
            previous.invalidate();
        } catch (IllegalStateException expired) {
            throw new AuthFailureException(HttpStatus.UNAUTHORIZED, "La sesión expiró. Recarga la página.");
        }
        request.getSession(true).setAttribute(LocalAuthService.SESSION_ATTRIBUTE, principal.username());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequestDTO change,
                                               Authentication authentication, HttpServletRequest request) {
        if (authentication == null || !(authentication.getPrincipal() instanceof LocalPrincipal principal)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        authService.changePassword(principal.username(), change.currentPassword(), change.newPassword(),
                request.getRemoteAddr());
        // Rota el identificador de sesion tras cambiar la credencial; el cliente vuelve a pedir CSRF y /me.
        var current = request.getSession(false);
        if (current != null) {
            try {
                current.invalidate();
            } catch (IllegalStateException expired) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }
        }
        request.getSession(true).setAttribute(LocalAuthService.SESSION_ATTRIBUTE, principal.username());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(AuthFailureException.class)
    ResponseEntity<ApiErrorDTO> authFailure(AuthFailureException failure) {
        return ResponseEntity.status(failure.status())
                .body(new ApiErrorDTO("Autenticación", failure.getMessage(), List.of()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiErrorDTO> invalidBody() {
        return ResponseEntity.badRequest()
                .body(new ApiErrorDTO("Solicitud inválida", "El cuerpo de la solicitud no es válido.", List.of()));
    }
}
