/**
 * Archivo: LoginRequestDTO.java. Modulo: certificados.
 * Credenciales locales de acceso; rechaza campos no previstos en el cuerpo JSON.
 */
package ec.edu.espe.sigi.certificates.core.dto.identity;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequestDTO(
        @NotBlank @Size(max = 60) @Pattern(regexp = "[A-Za-z0-9._-]{1,60}") String username,
        @NotBlank @Size(max = 100) String password) {

    @JsonAnySetter
    public void rejectUnexpectedField(String name, Object value) {
        throw new IllegalArgumentException("Solo se admiten usuario y contraseña.");
    }
}
