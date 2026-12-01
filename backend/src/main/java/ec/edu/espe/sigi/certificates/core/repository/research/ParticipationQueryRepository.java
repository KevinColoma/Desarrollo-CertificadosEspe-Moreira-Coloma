/**
 * Archivo: ParticipationQueryRepository.java. Modulo: certificados.
 * Registra el repositorio Spring Data sin exponer operaciones de escritura.
 */
package ec.edu.espe.sigi.certificates.core.repository.research;

import ec.edu.espe.sigi.certificates.core.model.research.Participation;
import org.springframework.data.repository.Repository;

public interface ParticipationQueryRepository extends Repository<Participation, Long>, ParticipationReadQueries {
}
