/**
 * Archivo: ParticipationFunctionId.java. Modulo: certificados.
 * Identifica una funcion por participacion y nombre.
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
public class ParticipationFunctionId implements Serializable {

    @Column(name = "ID_PARTICIPACION", nullable = false, precision = 10)
    private Long participationId;

    @Column(name = "FUNCION", nullable = false, length = 100)
    private String name;
}
