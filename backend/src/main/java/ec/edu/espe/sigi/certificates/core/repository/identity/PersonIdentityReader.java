package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;

import java.util.Optional;

/** Lectura interna por ID del servidor. No acredita atributos WSO2 ni acepta un titular desde HTTP. */
public interface PersonIdentityReader {

    Optional<PersonIdentityDTO> findById(long personId);

    /** Departamento registrado de la persona, si existe. No altera identidad ni roles. */
    default Optional<String> findDepartment(long personId) {
        return Optional.empty();
    }
}
