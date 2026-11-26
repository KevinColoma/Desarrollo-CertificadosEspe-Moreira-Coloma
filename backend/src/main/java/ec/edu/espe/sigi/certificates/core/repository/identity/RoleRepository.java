/**
 * Archivo: RoleRepository.java. Modulo: certificados.
 * Consulta el catalogo de roles sin exponer operaciones de escritura.
 */
package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.model.identity.Role;
import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface RoleRepository extends Repository<Role, Long> {

    Optional<Role> findById(Long id);

    Optional<Role> findByName(String name);
}
