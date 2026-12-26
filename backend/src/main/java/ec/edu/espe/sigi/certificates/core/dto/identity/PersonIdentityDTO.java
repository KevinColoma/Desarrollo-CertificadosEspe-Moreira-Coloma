/**
 * Archivo: PersonIdentityDTO.java. Modulo: certificados.
 * Contiene el resultado interno de una consulta de persona y sus roles.
 */
package ec.edu.espe.sigi.certificates.core.dto.identity;

import java.util.List;

public record PersonIdentityDTO(Long personId, String firstNames, String lastNames, List<String> roles) {

    public PersonIdentityDTO {
        roles = List.copyOf(roles);
    }
}
