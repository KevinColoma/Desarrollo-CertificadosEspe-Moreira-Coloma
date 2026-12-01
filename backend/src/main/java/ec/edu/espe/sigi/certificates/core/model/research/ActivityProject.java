/**
 * Archivo: ActivityProject.java. Modulo: certificados.
 * Mapea el vinculo entre actividad y proyecto y su observacion.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "ACTIVIDAD_PROYECTO", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActivityProject {

    @EmbeddedId
    private ActivityProjectId id;

    @MapsId("activityId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_ACTIVIDAD", nullable = false)
    private ResearchActivity activity;

    @MapsId("projectId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_PROYECTO", nullable = false)
    private ResearchProject project;

    @Column(name = "OBSERVACION", length = 500)
    private String observation;
}
