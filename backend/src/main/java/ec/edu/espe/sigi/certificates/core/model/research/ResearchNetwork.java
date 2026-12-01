/**
 * Archivo: ResearchNetwork.java. Modulo: certificados.
 * Mapea el alcance y el estado institucional de una red de investigacion.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "RED_INVESTIGACION", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResearchNetwork {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_RED", precision = 10)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_ACTIVIDAD", nullable = false, unique = true)
    private ResearchActivity activity;

    @Column(name = "ALCANCE", length = 100)
    private String scope;

    @Column(name = "ESTADO_INSTITUCIONAL", length = 100)
    private String institutionalStatus;
}
