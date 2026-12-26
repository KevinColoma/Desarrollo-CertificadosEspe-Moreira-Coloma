/**
 * Archivo: ChangePasswordRequestDTO.java. Modulo: certificados.
 * Solicitud de cambio de contraseña local (obligatorio en el primer acceso del administrador).
 */
package ec.edu.espe.sigi.certificates.core.dto.identity;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequestDTO(
        @NotBlank @Size(max = 100) String currentPassword,
        @NotBlank @Size(max = 100) String newPassword) {

    @JsonAnySetter
    public void rejectUnexpectedField(String name, Object value) {
        throw new IllegalArgumentException("Solo se admiten contraseña actual y nueva.");
    }
}
