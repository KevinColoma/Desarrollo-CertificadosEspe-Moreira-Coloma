/**
 * Archivo: Publication.java. Modulo: certificados.
 * Mapea los datos bibliograficos y los indicadores de una publicacion.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "PUBLICACION", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Publication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_PUBLICACION", precision = 10)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_ACTIVIDAD", nullable = false, unique = true)
    private ResearchActivity activity;

    @Column(name = "DOI", length = 255)
    private String doi;

    @Column(name = "REVISTA", length = 255)
    private String journal;

    @Column(name = "FECHA_PUBLICACION", columnDefinition = "DATE")
    private LocalDateTime publicationDate;

    @Column(name = "SJR", precision = 10, scale = 4)
    private BigDecimal sjr;

    @Column(name = "CUARTIL", length = 2)
    private String quartile;

    @Column(name = "H_INDEX", precision = 10)
    private Long hIndex;

    @Column(name = "ISSN", length = 9)
    private String issn;
}
