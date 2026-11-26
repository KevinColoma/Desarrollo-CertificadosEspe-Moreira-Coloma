/**
 * Archivo: Person.java. Modulo: certificados.
 * Mapea la identidad de una persona registrada en TESIS_ESPE.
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
@Table(name = "PERSONA", schema = "TESIS_ESPE")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Person {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_PERSONA", nullable = false)
    private Long id;

    @Column(name = "CEDULA", length = 20, nullable = false, unique = true)
    private String identification;

    @Column(name = "ID_DOCENTE", length = 50, unique = true)
    private String teacherId;

    @Column(name = "NOMBRES", length = 150, nullable = false)
    private String firstNames;

    @Column(name = "APELLIDOS", length = 150, nullable = false)
    private String lastNames;

    @Column(name = "CORREO", length = 255)
    private String email;

    @Column(name = "DEPARTAMENTO", length = 150)
    private String department;
}
