/**
 * Archivo: Certificate.java.
 * Modulo: certificados.
 * Que hace: representa la tabla de ejemplo CERTIFICADOS.CERTIFICATE.
 * Descripcion: permite validar la conexion a Oracle y el flujo CRUD de la plantilla base.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import ec.edu.espe.sigi.certificates.core.model.audit.Audit;
import ec.edu.espe.sigi.certificates.core.model.audit.RecordStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;


@Entity
@Table(name = "CERTIFICATE", schema = "CERTIFICADOS")
@Getter
@Setter
@NoArgsConstructor
public class Certificate {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "certificate_seq")
    @SequenceGenerator(
            name = "certificate_seq",
            sequenceName = "SEQ_CERTIFICATE",
            schema = "CERTIFICADOS",
            allocationSize = 1
    )
    @Column(name = "ID_CERTIFICATE", nullable = false)
    private Long id;

    @Column(name = "CODE", nullable = false, length = 50, unique = true)
    private String code;

    @Column(name = "NAME", nullable = false, length = 200)
    private String name;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", nullable = false, length = 20)
    private CertificateStatus status;

    @Embedded
    private Audit audit;

    @PrePersist
    void onCreate() {
        if (audit == null) {
            audit = new Audit();
        }
        if (audit.getCreatedAt() == null) {
            audit.setCreatedAt(Instant.now());
        }
        if (audit.getRecordStatus() == null) {
            audit.setRecordStatus(RecordStatus.A);
        }
    }

    @PreUpdate
    void onUpdate() {
        if (audit != null) {
            audit.setUpdatedAt(Instant.now());
        }
    }
}
