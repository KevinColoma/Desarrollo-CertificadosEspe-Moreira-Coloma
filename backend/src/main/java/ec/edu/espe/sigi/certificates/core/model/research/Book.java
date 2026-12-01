/**
 * Archivo: Book.java. Modulo: certificados.
 * Mapea la ficha bibliografica vinculada a una actividad de tipo libro.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

@Entity
@Table(name = "LIBRO", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_LIBRO", precision = 10)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ID_ACTIVIDAD", nullable = false, unique = true)
    private ResearchActivity activity;

    @Column(name = "ISBN", length = 30)
    private String isbn;

    @Column(name = "EDITORIAL", length = 150)
    private String publisher;

    @Column(name = "EDICION", length = 100)
    private String edition;

    @Column(name = "IDIOMA", length = 80)
    private String language;

    @Column(name = "FECHA_PUBLICACION", columnDefinition = "DATE")
    private LocalDateTime publicationDate;
}
