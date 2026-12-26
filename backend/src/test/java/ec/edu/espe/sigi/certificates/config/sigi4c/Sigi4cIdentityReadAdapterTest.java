package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class Sigi4cIdentityReadAdapterTest {

    @Test
    void constructsFromProtectedRoWithoutConnectionsOrReg() {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var ro = mock(VerifiedSigi4cDataSource.class);
        when(pools.read()).thenReturn(ro);
        new Sigi4cIdentityReadAdapter(pools);
        verify(pools).read();
        verifyNoMoreInteractions(pools);
        verifyNoInteractions(ro);
    }

    @Test
    void readsNamesAndSortedRecordedRolesUsingTheRealV2Join() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            new JdbcTemplate(store.owner).update("INSERT INTO SIGI4C_OWNER.PERSONA_ROL VALUES (7101, 2)");
            var identity = new Sigi4cIdentityReadAdapter(store.read).findById(7101).orElseThrow();
            assertThat(identity.personId()).isEqualTo(7101);
            assertThat(identity.firstNames()).isEqualTo("Carlos Alberto");
            assertThat(identity.lastNames()).isEqualTo("Andrade Vega");
            assertThat(identity.roles()).containsExactly("ANALISTA", "DOCENTE");
            assertThatThrownBy(() -> identity.roles().clear()).isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Test
    void preservesPeopleWithoutRolesAndUnrecognizedRoleNamesWithoutDefaults() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var adapter = new Sigi4cIdentityReadAdapter(store.read);
            assertThat(adapter.findById(7404).orElseThrow().roles()).isEmpty();
            assertThat(adapter.findById(7505).orElseThrow().roles()).containsExactly("CREATE_OWN_INTERNAL_REQUEST");
            assertThat(adapter.findById(7999)).isEmpty();
        }
    }

    @Test
    void rereadsRolesInsteadOfCachingAnIdentity() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var adapter = new Sigi4cIdentityReadAdapter(store.read);
            assertThat(adapter.findById(7101).orElseThrow().roles()).containsExactly("DOCENTE");
            new JdbcTemplate(store.owner).update(
                    "UPDATE SIGI4C_OWNER.PERSONA_ROL SET id_rol = 2 WHERE id_persona = 7101");
            assertThat(adapter.findById(7101).orElseThrow().roles()).containsExactly("ANALISTA");
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, 10_000_000_000L, Long.MAX_VALUE})
    void rejectsInvalidIdsBeforeRequestingAConnection(long id) {
        var read = mock(DataSource.class);
        var adapter = new Sigi4cIdentityReadAdapter(read);
        assertThatThrownBy(() -> adapter.findById(id)).isInstanceOf(InvalidDataAccessApiUsageException.class)
                .hasMessage("Invalid SIGI4C person identifier.");
        verifyNoInteractions(read);
    }

    @Test
    void propagatesJdbcFailureInsteadOfReturningAnAbsentIdentity() throws SQLException {
        var read = mock(DataSource.class);
        when(read.getConnection()).thenThrow(new SQLException("Synthetic infrastructure failure"));
        assertThatThrownBy(() -> new Sigi4cIdentityReadAdapter(read).findById(7101))
                .isInstanceOf(DataAccessException.class).hasRootCauseInstanceOf(SQLException.class);
    }

    @Test
    void bindsTheIdInOneSelectAndNeverReadsHistoricalOrRegistrationObjects() throws Exception {
        var jdbc = jdbcRows(List.of(row()));
        var result = new Sigi4cIdentityReadAdapter(jdbc.source()).findById(7101).orElseThrow();
        assertThat(result.roles()).containsExactly("DOCENTE");
        var sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc.connection()).prepareStatement(sql.capture());
        assertThat(sql.getValue()).contains(
                "FROM SIGI4C_OWNER.PERSONA p",
                "LEFT JOIN SIGI4C_OWNER.PERSONA_ROL pr ON pr.ID_PERSONA = p.ID_PERSONA",
                "LEFT JOIN SIGI4C_OWNER.ROL r ON r.ID_ROL = pr.ID_ROL",
                "WHERE p.ID_PERSONA = ?").doesNotContain("TESIS_ESPE", "SIGI4C_REG", "7101");
        verify(jdbc.statement()).setObject(1, 7101L);
        verify(jdbc.statement()).executeQuery();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("inconsistentRows")
    void rejectsAmbiguityAndInconsistencyWithoutIncludingDataInTheError(
            String scenario, List<Map<String, Object>> rows) throws Exception {
        var jdbc = jdbcRows(rows);
        assertThatThrownBy(() -> new Sigi4cIdentityReadAdapter(jdbc.source()).findById(7101))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessage("SIGI4C identity data is inconsistent.");
    }

    private static Stream<Arguments> inconsistentRows() {
        var differentPerson = change("PERSON_ID", 7202L);
        var differentName = change("FIRST_NAMES", "Different synthetic name");
        differentName.put("LINK_ROLE_ID", 2L);
        differentName.put("ROLE_ID", 2L);
        differentName.put("ROLE_NAME", "ANALISTA");
        var repeatedName = change("LINK_ROLE_ID", 2L);
        repeatedName.put("ROLE_ID", 2L);
        var noRole = row();
        for (String key : List.of("LINK_PERSON_ID", "LINK_ROLE_ID", "ROLE_ID", "ROLE_NAME")) {
            noRole.put(key, null);
        }
        return Stream.of(
                Arguments.of("wrong person", List.of(differentPerson)),
                Arguments.of("null person", List.of(change("PERSON_ID", null))),
                Arguments.of("fractional person", List.of(change("PERSON_ID", new BigDecimal("7101.5")))),
                Arguments.of("missing first names", List.of(change("FIRST_NAMES", null))),
                Arguments.of("blank last names", List.of(change("LAST_NAMES", " "))),
                Arguments.of("duplicate rows", List.of(row(), row())),
                Arguments.of("duplicate people without relations", List.of(noRole, noRole)),
                Arguments.of("mixed missing and present relation", List.of(noRole, row())),
                Arguments.of("conflicting names", List.of(row(), differentName)),
                Arguments.of("dangling role relation", List.of(change("ROLE_ID", null))),
                Arguments.of("mismatched role", List.of(change("ROLE_ID", 2L))),
                Arguments.of("wrong relation owner", List.of(change("LINK_PERSON_ID", 7202L))),
                Arguments.of("missing relation role", List.of(change("LINK_ROLE_ID", null))),
                Arguments.of("blank role name", List.of(change("ROLE_NAME", " "))),
                Arguments.of("fractional role", List.of(change("ROLE_ID", new BigDecimal("1.5")))),
                Arguments.of("out of range role", List.of(change("ROLE_ID", 10_000_000_000L))),
                Arguments.of("duplicate catalog name", List.of(row(), repeatedName))
        );
    }

    private static Map<String, Object> row() {
        return new LinkedHashMap<>(Map.of(
                "PERSON_ID", 7101L, "FIRST_NAMES", "Docente", "LAST_NAMES", "Uno",
                "LINK_PERSON_ID", 7101L, "LINK_ROLE_ID", 1L, "ROLE_ID", 1L, "ROLE_NAME", "DOCENTE"));
    }

    private static Map<String, Object> change(String key, Object value) {
        var row = row();
        row.put(key, value);
        return row;
    }

    // Resultados JDBC deliberadamente corruptos: no se relajan PK/FK de los fixtures H2 validos.
    private static FakeJdbc jdbcRows(List<Map<String, Object>> rows) throws SQLException {
        var source = mock(DataSource.class);
        var connection = mock(Connection.class);
        var statement = mock(PreparedStatement.class);
        var result = mock(ResultSet.class);
        var index = new AtomicInteger(-1);
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(result);
        when(result.next()).thenAnswer(call -> index.incrementAndGet() < rows.size());
        when(result.getBigDecimal(anyString())).thenAnswer(call -> {
            Object value = rows.get(index.get()).get(call.getArgument(0));
            return value == null ? null : new BigDecimal(value.toString());
        });
        when(result.getString(anyString())).thenAnswer(call -> rows.get(index.get()).get(call.getArgument(0)));
        return new FakeJdbc(source, connection, statement);
    }

    private record FakeJdbc(DataSource source, Connection connection, PreparedStatement statement) {}
}
