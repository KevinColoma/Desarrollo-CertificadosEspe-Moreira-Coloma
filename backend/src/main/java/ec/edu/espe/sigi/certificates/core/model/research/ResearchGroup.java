/**
 * Archivo: ResearchGroup.java. Modulo: certificados.
 * Mapea los datos institucionales de un grupo de investigacion.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "GRUPO_INVESTIGACION", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ResearchGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_GRUPO", precision = 10)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_ACTIVIDAD", nullable = false, unique = true)
    private ResearchActivity activity;

    @Column(name = "CODIGO", length = 100)
    private String code;

    @Column(name = "ESTADO_INSTITUCIONAL", length = 100)
    private String institutionalStatus;
}
