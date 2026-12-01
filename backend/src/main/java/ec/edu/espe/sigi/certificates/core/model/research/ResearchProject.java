/**
 * Archivo: ResearchProject.java. Modulo: certificados.
 * Mapea los datos registrados de un proyecto de investigacion.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

@Entity
@Table(name = "PROYECTO_INVESTIGACION", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResearchProject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_PROYECTO", precision = 10)
    private Long id;

    @Column(name = "CODIGO", unique = true, length = 100)
    private String code;

    @Column(name = "NOMBRE", nullable = false, length = 255)
    private String name;

    @Column(name = "ESTADO", nullable = false, length = 30)
    private String status;

    @Column(name = "FECHA_INICIO", columnDefinition = "DATE")
    private LocalDateTime startDate;

    @Column(name = "FECHA_FIN", columnDefinition = "DATE")
    private LocalDateTime endDate;

    @Column(name = "FECHA_LIQUIDACION", columnDefinition = "DATE")
    private LocalDateTime settlementDate;

    @Column(name = "OBSERVACION_ESTADO", length = 500)
    private String statusObservation;
}
