/**
 * Archivo: ResearchActivity.java. Modulo: certificados.
 * Mapea los datos comunes de libros, publicaciones, grupos y redes.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "ACTIVIDAD_CERTIFICABLE", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResearchActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_ACTIVIDAD", precision = 10)
    private Long id;

    @Column(name = "CATEGORIA", nullable = false, length = 30)
    private String category;

    @Column(name = "NOMBRE", nullable = false, length = 255)
    private String name;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "DESCRIPCION")
    private String description;
}
