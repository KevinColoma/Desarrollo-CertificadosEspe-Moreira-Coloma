/**
 * Archivo: ParameterDTO.java. Modulo: certificados.
 * Contrato de los parametros de flujo administrables del sistema.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDateTime;

public record ParameterDTO(String key, String value, String description, String type,
                           LocalDateTime updatedAt, String updatedBy) {

    public record UpdateRequest(String value) {
    }
}
