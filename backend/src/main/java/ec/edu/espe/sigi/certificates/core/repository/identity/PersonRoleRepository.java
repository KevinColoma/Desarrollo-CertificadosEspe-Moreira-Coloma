/**
 * Archivo: PersonRoleRepository.java. Modulo: certificados.
 * Lee la relacion persona-rol y proyecta los nombres del catalogo.
 */
package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.model.identity.PersonRole;
import ec.edu.espe.sigi.certificates.core.model.identity.PersonRoleId;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PersonRoleRepository extends Repository<PersonRole, PersonRoleId> {

    Optional<PersonRole> findById(PersonRoleId id);

    @Query("""
            select role.name
            from PersonRole personRole
            join personRole.role role
            where personRole.id.personId = :personId
            order by role.name
            """)
    List<String> findRoleNamesByPersonId(@Param("personId") Long personId);
}
