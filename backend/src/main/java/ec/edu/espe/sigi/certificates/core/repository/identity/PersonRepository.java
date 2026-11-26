/**
 * Archivo: PersonRepository.java. Modulo: certificados.
 * Consulta personas por los identificadores unicos del modelo V2.
 */
package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.model.identity.Person;
import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface PersonRepository extends Repository<Person, Long> {

    Optional<Person> findById(Long id);

    Optional<Person> findByIdentification(String identification);

    Optional<Person> findByTeacherId(String teacherId);
}
