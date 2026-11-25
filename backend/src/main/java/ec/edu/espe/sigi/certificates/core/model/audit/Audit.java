/**
 * Archivo: Audit.java.
 * Modulo: certificados.
 * Que hace: agrupa los campos comunes de auditoria y borrado logico.
 * Descripcion: se incrusta en las entidades para registrar creacion, modificacion y estado.
 */
package ec.edu.espe.sigi.certificates.core.model.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;


@Getter
@Setter
@Embeddable
public class Audit {

    @Column(name = "CREATED_BY", nullable = false, length = 50)
    private String createdBy;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    @Column(name = "UPDATED_BY", length = 50)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private Instant updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "RECORD_STATUS", nullable = false, length = 1)
    private RecordStatus recordStatus;
}
