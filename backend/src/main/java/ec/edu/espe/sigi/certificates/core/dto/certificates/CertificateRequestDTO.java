/**
 * Archivo: CertificateRequestDTO.java.
 * Modulo: certificados.
 * Que hace: define los datos de entrada para crear o actualizar un certificado.
 * Descripcion: aplica validaciones declarativas antes de llegar al servicio.
 */
package ec.edu.espe.sigi.certificates.core.dto.certificates;

import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;


@Getter
@Setter
public class CertificateRequestDTO {

    @NotBlank(message = "El codigo es obligatorio")
    @Size(max = 50, message = "El codigo no puede superar los 50 caracteres")
    private String code;

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 200, message = "El nombre no puede superar los 200 caracteres")
    private String name;

    @Size(max = 500, message = "La descripcion no puede superar los 500 caracteres")
    private String description;

    @NotNull(message = "El estado es obligatorio")
    private CertificateStatus status;
}
