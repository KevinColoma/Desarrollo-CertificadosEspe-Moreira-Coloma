/**
 * Archivo: DuplicateRequestPairException.java. Modulo: certificados.
 * Identifica exclusivamente una violacion de UQ_SOL_PERSONA_PART.
 */
package ec.edu.espe.sigi.certificates.core.exception;

import org.springframework.dao.DataIntegrityViolationException;

public class DuplicateRequestPairException extends DataIntegrityViolationException {

    public DuplicateRequestPairException(Throwable cause) {
        super("The owner and participation pair already has a request.", cause);
    }
}
