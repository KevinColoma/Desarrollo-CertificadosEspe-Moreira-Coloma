package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;

import java.util.Optional;

/** Lectura interna por ID del servidor. No acredita atributos WSO2 ni acepta un titular desde HTTP. */
public interface PersonIdentityReader {

    Optional<PersonIdentityDTO> findById(long personId);
}
