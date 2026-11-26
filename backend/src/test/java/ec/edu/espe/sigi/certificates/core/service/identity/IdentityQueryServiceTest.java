/**
 * Archivo: IdentityQueryServiceTest.java. Modulo: certificados.
 * Comprueba la resolucion de identidades sin base de datos ni servidor.
 */
package ec.edu.espe.sigi.certificates.core.service.identity;

import ec.edu.espe.sigi.certificates.core.mapper.identity.PersonIdentityMapper;
import ec.edu.espe.sigi.certificates.core.model.identity.Person;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdentityQueryServiceTest {

    @Mock
    private PersonRepository persons;

    @Mock
    private PersonRoleRepository personRoles;

    @Mock
    private Person person;

    private IdentityQueryService service;

    @BeforeEach
    void setUp() {
        service = new IdentityQueryService(persons, personRoles, Mappers.getMapper(PersonIdentityMapper.class));
    }

    @Test
    void shouldReturnIdentityAndRoleNamesAsStored() {
        when(persons.findByIdentification("ID-TEST")).thenReturn(Optional.of(person));
        when(person.getId()).thenReturn(1L);
        when(person.getFirstNames()).thenReturn("Nombre");
        when(person.getLastNames()).thenReturn("Prueba");
        when(personRoles.findRoleNamesByPersonId(1L))
                .thenReturn(List.of("ANALISTA", "DIRECTOR_INVESTIGACION", "ROL_NUEVO"));

        var identity = service.findByIdentification("ID-TEST").orElseThrow();

        assertThat(identity.personId()).isEqualTo(1L);
        assertThat(identity.firstNames()).isEqualTo("Nombre");
        assertThat(identity.lastNames()).isEqualTo("Prueba");
        assertThat(identity.roles()).containsExactly("ANALISTA", "DIRECTOR_INVESTIGACION", "ROL_NUEVO");
    }

    @Test
    void shouldFindByTeacherIdWithoutAssigningDefaultRoles() {
        when(persons.findByTeacherId("TEACHER-TEST")).thenReturn(Optional.of(person));
        when(person.getId()).thenReturn(2L);
        when(personRoles.findRoleNamesByPersonId(2L)).thenReturn(List.of());

        var identity = service.findByTeacherId("TEACHER-TEST").orElseThrow();

        assertThat(identity.personId()).isEqualTo(2L);
        assertThat(identity.roles()).isEmpty();
    }

    @Test
    void shouldNotQueryRolesWhenPersonIsMissing() {
        when(persons.findById(3L)).thenReturn(Optional.empty());

        assertThat(service.findById(3L)).isEmpty();
        verifyNoInteractions(personRoles);
    }

    @Test
    void shouldNotQueryForBlankIdentifiers() {
        assertThat(service.findByIdentification(" ")).isEmpty();
        assertThat(service.findByTeacherId(null)).isEmpty();
        verifyNoInteractions(persons, personRoles);
    }
}
