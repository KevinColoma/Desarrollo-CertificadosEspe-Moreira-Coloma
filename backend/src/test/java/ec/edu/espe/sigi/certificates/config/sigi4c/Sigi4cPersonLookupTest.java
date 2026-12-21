
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cPersonLookupTest {

    private Sigi4cPersonLookup lookup;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareDatabase() {
        String name = "identity4c_"
                + UUID.randomUUID().toString().replace("-", "");

        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + name
                        + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                "sa", "");

        jdbc = new JdbcTemplate(dataSource);

        jdbc.execute("CREATE SCHEMA SIGI4C_OWNER");

        jdbc.execute("""
                CREATE TABLE SIGI4C_OWNER.PERSONA (
                    ID_PERSONA BIGINT PRIMARY KEY,
                    CEDULA VARCHAR(20),
                    ID_DOCENTE VARCHAR(50)
                )
                """);

        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.PERSONA
                VALUES (?, ?, ?)
                """, 101L, "0102030405", "DOC-101");

        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.PERSONA
                VALUES (?, ?, ?)
                """, 202L, "0203040506", "DOC-202");

        lookup = new Sigi4cPersonLookup(dataSource);
    }

    @Test
    void resolvesPersonByIdentification() {
        var result = lookup.findPersonId(
                Sigi4cPersonLookup.Identifier.CEDULA,
                "0102030405");

        assertThat(result.isPresent()).isTrue();
        assertThat(result.getAsLong()).isEqualTo(101L);
    }

    @Test
    void resolvesPersonByTeacherId() {
        var result = lookup.findPersonId(
                Sigi4cPersonLookup.Identifier.ID_DOCENTE,
                "DOC-202");

        assertThat(result.isPresent()).isTrue();
        assertThat(result.getAsLong()).isEqualTo(202L);
    }

    @Test
    void rejectsUnknownPerson() {
        var result = lookup.findPersonId(
                Sigi4cPersonLookup.Identifier.CEDULA,
                "9999999999");

        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void rejectsAmbiguousIdentity() {
        // Simula una anomalia de integridad.
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.PERSONA
                VALUES (?, ?, ?)
                """, 303L, "0102030405", "DOC-303");

        assertThatThrownBy(() -> lookup.findPersonId(
                Sigi4cPersonLookup.Identifier.CEDULA,
                "0102030405"))
                .isInstanceOf(
                        IncorrectResultSizeDataAccessException.class);
    }

    @Test
    void rejectsInvalidIdentifiers() {
        assertThatThrownBy(() -> lookup.findPersonId(
                Sigi4cPersonLookup.Identifier.CEDULA,
                ""))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> lookup.findPersonId(
                Sigi4cPersonLookup.Identifier.ID_DOCENTE,
                " DOC-101"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void doesNotInterpretIdentifierAsSql() {
        var result = lookup.findPersonId(
                Sigi4cPersonLookup.Identifier.CEDULA,
                "' OR 1=1 --");

        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void constructionDoesNotOpenConnections() {
        var dataSource =
                mock(javax.sql.DataSource.class);

        new Sigi4cPersonLookup(dataSource);

        verifyNoInteractions(dataSource);
    }
}

