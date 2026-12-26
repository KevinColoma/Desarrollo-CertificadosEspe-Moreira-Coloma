/**
 * Archivo: AuthFailureException.java. Modulo: certificados.
 * Error de autenticacion local con estado HTTP explicito para el controlador de sesion.
 */
package ec.edu.espe.sigi.certificates.security;

import org.springframework.http.HttpStatus;

public class AuthFailureException extends RuntimeException {

    private final HttpStatus status;

    public AuthFailureException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
