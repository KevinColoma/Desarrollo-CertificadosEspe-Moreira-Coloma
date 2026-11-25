/**
 * Archivo: ApiErrorDTO.java.
 * Modulo: certificados.
 * Que hace: define el formato unico de error de la API.
 * Descripcion: las claves van en ingles y los valores se muestran al usuario en espanol.
 */
package ec.edu.espe.sigi.certificates.core.dto.error;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;


@Getter
@AllArgsConstructor
public class ApiErrorDTO {

    private final String summary;
    private final String message;
    private final List<FieldErrorDTO> errors;
}
