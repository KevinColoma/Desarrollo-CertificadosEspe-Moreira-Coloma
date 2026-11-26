/**
 * Archivo: PersonRoleId.java. Modulo: certificados.
 * Representa la clave primaria compuesta de PERSONA_ROL.
 */
package ec.edu.espe.sigi.certificates.core.model.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class PersonRoleId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "ID_PERSONA", nullable = false)
    private Long personId;

    @Column(name = "ID_ROL", nullable = false)
    private Long roleId;
}
