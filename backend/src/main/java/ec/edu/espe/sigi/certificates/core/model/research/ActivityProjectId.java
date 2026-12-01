/**
 * Archivo: ActivityProjectId.java. Modulo: certificados.
 * Identifica el vinculo entre una actividad y un proyecto.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActivityProjectId implements Serializable {

    @Column(name = "ID_ACTIVIDAD", nullable = false, precision = 10)
    private Long activityId;

    @Column(name = "ID_PROYECTO", nullable = false, precision = 10)
    private Long projectId;
}
