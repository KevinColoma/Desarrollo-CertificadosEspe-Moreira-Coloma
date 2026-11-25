/**
 * Archivo: FieldErrorDTO.java.
 * Modulo: certificados.
 * Que hace: describe un error de validacion por campo.
 * Descripcion: se usa dentro de la respuesta uniforme de errores.
 */
package ec.edu.espe.sigi.certificates.core.dto.error;

import lombok.AllArgsConstructor;
import lombok.Getter;


@Getter
@AllArgsConstructor
public class FieldErrorDTO {

    private final String field;
    private final String message;
}
