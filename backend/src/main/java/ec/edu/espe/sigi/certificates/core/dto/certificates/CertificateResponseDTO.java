/**
 * Archivo: CertificateResponseDTO.java.
 * Modulo: certificados.
 * Que hace: define los datos de salida de un certificado.
 * Descripcion: no expone la entidad JPA ni campos internos innecesarios.
 */
package ec.edu.espe.sigi.certificates.core.dto.certificates;

import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;


@Getter
@Setter
public class CertificateResponseDTO {

    private Long id;
    private String code;
    private String name;
    private String description;
    private CertificateStatus status;
    private Instant createdAt;
    private Instant updatedAt;
}
