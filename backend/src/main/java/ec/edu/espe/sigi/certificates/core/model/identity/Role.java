/**
 * Archivo: Role.java. Modulo: certificados.
 * Mapea el catalogo de roles registrados en TESIS_ESPE.
 */
package ec.edu.espe.sigi.certificates.core.model.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "ROL", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_ROL", nullable = false)
    private Long id;

    @Column(name = "NOMBRE", length = 50, nullable = false, unique = true)
    private String name;

    @Column(name = "DESCRIPCION", length = 255)
    private String description;
}
