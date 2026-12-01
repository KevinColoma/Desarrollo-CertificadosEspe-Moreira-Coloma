/**
 * Archivo: ParticipationFunction.java. Modulo: certificados.
 * Mapea las funciones academicas registradas para una participacion.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "PARTICIPACION_FUNCION", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParticipationFunction {

    @EmbeddedId
    private ParticipationFunctionId id;

    @MapsId("participationId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_PARTICIPACION", nullable = false)
    private Participation participation;

    @Column(name = "DESCRIPCION", length = 255)
    private String description;
}
