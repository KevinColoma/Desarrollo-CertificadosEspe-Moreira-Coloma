/**
 * Archivo: PersonIdentityMapper.java. Modulo: certificados.
 * Proyecta la persona y sus roles registrados al DTO de consulta interna.
 */
package ec.edu.espe.sigi.certificates.core.mapper.identity;

import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.model.identity.Person;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface PersonIdentityMapper {

    @Mapping(target = "personId", source = "person.id")
    PersonIdentityDTO toDTO(Person person, List<String> roles);
}
