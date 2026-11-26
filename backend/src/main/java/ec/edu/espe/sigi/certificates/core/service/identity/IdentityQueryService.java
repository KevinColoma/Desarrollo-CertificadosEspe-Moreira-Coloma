/**
 * Archivo: IdentityQueryService.java. Modulo: certificados.
 * Resuelve personas existentes y sus roles en una transaccion de solo lectura.
 */
package ec.edu.espe.sigi.certificates.core.service.identity;

import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.mapper.identity.PersonIdentityMapper;
import ec.edu.espe.sigi.certificates.core.model.identity.Person;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IdentityQueryService {

    private final PersonRepository personRepository;
    private final PersonRoleRepository personRoleRepository;
    private final PersonIdentityMapper mapper;

    public Optional<PersonIdentityDTO> findById(long id) {
        return personRepository.findById(id).map(this::toIdentity);
    }

    public Optional<PersonIdentityDTO> findByIdentification(String identification) {
        if (!StringUtils.hasText(identification)) {
            return Optional.empty();
        }
        return personRepository.findByIdentification(identification).map(this::toIdentity);
    }

    public Optional<PersonIdentityDTO> findByTeacherId(String teacherId) {
        if (!StringUtils.hasText(teacherId)) {
            return Optional.empty();
        }
        return personRepository.findByTeacherId(teacherId).map(this::toIdentity);
    }

    private PersonIdentityDTO toIdentity(Person person) {
        return mapper.toDTO(person, personRoleRepository.findRoleNamesByPersonId(person.getId()));
    }
}
