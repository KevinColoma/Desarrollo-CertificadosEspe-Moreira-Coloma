/**
 * Archivo: BusinessException.java.
 * Modulo: certificados.
 * Que hace: representa un error de regla de negocio.
 * Descripcion: el handler global la traduce a HTTP 400 con un mensaje para el usuario.
 */
package ec.edu.espe.sigi.certificates.core.exception;


public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
