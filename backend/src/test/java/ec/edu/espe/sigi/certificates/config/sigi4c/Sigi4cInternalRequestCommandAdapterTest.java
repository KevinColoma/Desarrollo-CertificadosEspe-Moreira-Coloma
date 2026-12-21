
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.exception.DuplicateRequestPairException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.CallableStatementCallback;
import org.springframework.jdbc.core.CallableStatementCreator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.mockito.ArgumentCaptor;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class Sigi4cInternalRequestCommandAdapterTest {

    private Sigi4cInternalRequestCommandAdapter adapter;

    @BeforeEach
    void prepare() {
        var datasource = new DriverManagerDataSource(
                "jdbc:h2:mem:reg4c_"
                        + UUID.randomUUID().toString().replace("-", "")
                        + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                "sa", "");

        var jdbc = new JdbcTemplate(datasource);

        jdbc.execute("CREATE SCHEMA SIGI4C_OWNER");

        jdbc.execute("""
                CREATE TABLE SIGI4C_OWNER.PART_TEST (
                    id_persona BIGINT,
                    id_participacion BIGINT
                )
                """);

        jdbc.execute("""
                CREATE VIEW SIGI4C_OWNER.V_REG_PARTICIPACION AS
                SELECT id_persona, id_participacion
                FROM SIGI4C_OWNER.PART_TEST
                """);

        jdbc.execute("""
                CREATE TABLE SIGI4C_OWNER.PRIOR_TEST (
                    id_persona BIGINT,
                    id_participacion BIGINT,
                    es_interna INTEGER,
                    id_solicitud BIGINT,
                    estado VARCHAR(30),
                    fecha_solicitud TIMESTAMP,
                    id_certificado BIGINT,
                    identificador VARCHAR(100),
                    fecha_emision TIMESTAMP
                )
                """);

        jdbc.execute("""
                CREATE VIEW SIGI4C_OWNER.V_REG_SOLICITUD_PREVIA AS
                SELECT * FROM SIGI4C_OWNER.PRIOR_TEST
                """);

        jdbc.update(
                "INSERT INTO SIGI4C_OWNER.PART_TEST VALUES (?, ?)",
                10L, 501L);

        jdbc.execute("""
                INSERT INTO SIGI4C_OWNER.PRIOR_TEST
                VALUES (10, 501, 1, 1001, 'REGISTRADA',
                        TIMESTAMP '2026-12-01 10:00:00',
                        NULL, NULL, NULL)
                """);

        jdbc.execute("""
                INSERT INTO SIGI4C_OWNER.PRIOR_TEST
                VALUES (20, 601, 0, NULL, NULL,
                        NULL, NULL, NULL, NULL)
                """);

        adapter = new Sigi4cInternalRequestCommandAdapter(jdbc);
    }

    @Test
    void checksParticipationOwnership() {
        assertThat(adapter.ownsParticipation(10, 501)).isTrue();
        assertThat(adapter.ownsParticipation(20, 501)).isFalse();
    }

    @Test
    void readsPriorInternalRequest() {
        var prior = adapter.findPrior(10, 501).orElseThrow();

        assertThat(prior.internalRequest()).isNotNull();
        assertThat(prior.internalRequest().requestId())
                .isEqualTo(1001L);
        assertThat(prior.internalRequest().certificate()).isNull();
    }

    @Test
    void distinguishesExternalRequest() {
        var prior = adapter.findPrior(20, 601).orElseThrow();

        assertThat(prior.internalRequest()).isNull();
    }

    @Test
    void doesNotRevealOtherOwnersPriorRequest() {
        assertThat(adapter.findPrior(10, 601)).isEmpty();
    }

    @Test
    void validatesIds() {
        assertThatThrownBy(
                () -> adapter.insertRegistered(0, 501))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(
                () -> adapter.ownsParticipation(10, 10_000_000_000L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void callsOnlyAuthorizedProcedure() throws SQLException {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var repository = new Sigi4cInternalRequestCommandAdapter(jdbc);

        repository.insertRegistered(10, 501);

        var creator = ArgumentCaptor.forClass(
                CallableStatementCreator.class);

        verify(jdbc).execute(
                creator.capture(),
                any(CallableStatementCallback.class));

        Connection connection = mock(Connection.class);
        CallableStatement call = mock(CallableStatement.class);

        when(connection.prepareCall(
                "{call SIGI4C_OWNER.REGISTRAR_INTERNA(?, ?)}"))
                .thenReturn(call);

        creator.getValue().createCallableStatement(connection);

        verify(call).setLong(1, 10L);
        verify(call).setLong(2, 501L);
    }

    @Test
    void identifiesOnlyApprovedUniqueViolation() {
        SQLException approved = new SQLException(
                "ORA-00001: unique constraint "
                        + "(SIGI4C_OWNER.UQ_SOL_PERSONA_PART) violated",
                "23000", 1);

        SQLException unrelated = new SQLException(
                "ORA-00001: unique constraint "
                        + "(SIGI4C_OWNER.OTHER_UNIQUE) violated",
                "23000", 1);

        assertThat(
                Sigi4cInternalRequestCommandAdapter
                        .isPairDuplicate(approved)).isTrue();

        assertThat(
                Sigi4cInternalRequestCommandAdapter
                        .isPairDuplicate(unrelated)).isFalse();
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void convertsOnlyExpectedDuplicateException() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        var repository = new Sigi4cInternalRequestCommandAdapter(jdbc);

        var sqlError = new SQLException(
                "ORA-00001: unique constraint "
                        + "(SIGI4C_OWNER.UQ_SOL_PERSONA_PART) violated",
                "23000", 1);

        var failure = new DataIntegrityViolationException(
                "Unique constraint violation", sqlError);

        doThrow(failure).when(jdbc).execute(
                any(CallableStatementCreator.class),
                any(CallableStatementCallback.class));

        assertThatThrownBy(
                () -> repository.insertRegistered(10, 501))
                .isInstanceOf(DuplicateRequestPairException.class);
    }
}

