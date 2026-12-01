/**
 * Archivo: Participation.java. Modulo: certificados.
 * Mapea el titular, destino y periodo de una participacion registrada.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import ec.edu.espe.sigi.certificates.core.model.identity.Person;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

@Entity
@Table(name = "PARTICIPACION", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_PARTICIPACION", precision = 10)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_PERSONA", nullable = false)
    private Person person;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PROYECTO")
    private ResearchProject project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_ACTIVIDAD")
    private ResearchActivity activity;

    @Enumerated(EnumType.STRING)
    @Column(name = "ESTADO", length = 30, nullable = false)
    private ParticipationStatus status;

    @Column(name = "OBSERVACION", length = 500)
    private String observation;

    @Column(name = "FECHA_INICIO_PARTICIPACION", columnDefinition = "DATE")
    private LocalDateTime startDate;

    @Column(name = "FECHA_FIN_PARTICIPACION", columnDefinition = "DATE")
    private LocalDateTime endDate;
}
