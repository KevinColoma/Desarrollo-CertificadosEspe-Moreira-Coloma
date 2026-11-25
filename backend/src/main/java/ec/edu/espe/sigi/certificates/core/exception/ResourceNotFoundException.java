/**
 * Archivo: ResourceNotFoundException.java.
 * Modulo: certificados.
 * Que hace: representa un recurso inexistente.
 * Descripcion: el handler global la traduce a HTTP 404.
 */
package ec.edu.espe.sigi.certificates.core.exception;


public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
