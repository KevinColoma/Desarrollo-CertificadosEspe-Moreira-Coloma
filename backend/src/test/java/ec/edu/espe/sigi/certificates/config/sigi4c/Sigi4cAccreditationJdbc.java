/**
 * Archivo: Sigi4cAccreditationJdbc.java. Modulo: certificados.
 * Respuestas JDBC artificiales de catalogo; NO representan una PDB ni conectan a un driver.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

final class Sigi4cAccreditationJdbc {
    final Connection connection = mock(Connection.class);
    final List<String> sql = new ArrayList<>();
    final DataSource raw = mock(DataSource.class);
    final DataSource protectedSource;
    final boolean registration;
    BiFunction<String, List<List<Object>>, List<List<Object>>> alter = (query, rows) -> rows;

    Sigi4cAccreditationJdbc(boolean registration) throws SQLException {
        this.registration = registration;
        when(raw.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(connection.getTransactionIsolation()).thenReturn(Connection.TRANSACTION_READ_COMMITTED);
        var direct = mock(java.sql.Statement.class);
        when(connection.createStatement()).thenReturn(direct);
        when(direct.executeQuery(anyString())).thenAnswer(call -> {
            String query = call.getArgument(0);
            sql.add(query);
            return result(alter.apply(query, rows(query)));
        });
        when(connection.prepareStatement(anyString())).thenAnswer(call -> {
            String query = call.getArgument(0);
            sql.add(query);
            var statement = mock(PreparedStatement.class);
            when(statement.executeQuery()).thenAnswer(queryCall -> result(alter.apply(query, rows(query))));
            return statement;
        });
        protectedSource = new VerifiedSigi4cDataSource(raw, registration
                ? Sigi4cConnectionGuard.Purpose.REGISTER : Sigi4cConnectionGuard.Purpose.READ);
    }

    private List<List<Object>> rows(String query) {
        if (query.contains("SIGI4C_IDENTITY.SIGI4C_DESTINATION d")) {
            var row = new ArrayList<Object>();
            java.util.Collections.addAll(row, "XE", "SIGI4C", "sigi4c",
                    registration ? "SIGI4C_REG" : "SIGI4C_RO",
                    registration ? "SIGI4C_REG" : "SIGI4C_RO", null, 8L, 8L, "SIGI4C",
                    1920191437L, "61A7589F43EB011FE063020013ACF074", "READ WRITE");
            return List.of(row);
        }
        if (query.contains("SELECT PRIVILEGE FROM SESSION_PRIVS")) return List.of(List.of("CREATE SESSION"));
        if (query.contains("FROM SESSION_ROLES")) return List.of(List.of(0L));
        if (query.contains("GRANTEE = 'PUBLIC'")) return List.of(List.of(0L));
        if (query.contains("SELECT TABLE_SCHEMA")) {
            var rows = new ArrayList<List<Object>>();
            rows.add(grant("SIGI4C_IDENTITY", "SIGI4C_DESTINATION", "READ"));
            if (registration) {
                rows.add(grant("SIGI4C_OWNER", "V_REG_PARTICIPACION", "READ"));
                rows.add(grant("SIGI4C_OWNER", "V_REG_SOLICITUD_PREVIA", "READ"));
                rows.add(grant("SIGI4C_OWNER", "REGISTRAR_INTERNA", "EXECUTE"));
            } else {
                // Lista independiente del codigo acreditador, derivada de la matriz de instalacion revisada.
                for (String name : List.of("PERSONA", "ROL", "PERSONA_ROL", "PROYECTO_INVESTIGACION",
                        "ACTIVIDAD_CERTIFICABLE", "ACTIVIDAD_PROYECTO", "LIBRO", "PUBLICACION",
                        "GRUPO_INVESTIGACION", "RED_INVESTIGACION", "PARTICIPACION", "PARTICIPACION_FUNCION",
                        "V_RO_SOLICITUD_INTERNA")) {
                    rows.add(grant("SIGI4C_OWNER", name, "READ"));
                }
            }
            return rows;
        }
        if (query.startsWith("SELECT 1 FROM SIGI4C_OWNER.")) return List.of();
        if (query.contains("FROM ALL_OBJECTS")) return List.of(List.of(1L));
        if (query.contains("FROM ALL_PROCEDURES")) return List.of(List.of("DEFINER"));
        if (query.contains("FROM ALL_ARGUMENTS")) return List.of(
                List.of("P_PERSONA", 1, "IN", "NUMBER", "N", 0),
                List.of("P_PARTICIPACION", 2, "IN", "NUMBER", "N", 0));
        throw new AssertionError("Unexpected synthetic query");
    }

    static List<Object> grant(String owner, String name, String privilege) {
        return List.of(owner, name, privilege, "NO", "NO", "NO", "NO");
    }

    private static ResultSet result(List<List<Object>> rows) throws SQLException {
        var result = mock(ResultSet.class);
        var metadata = mock(ResultSetMetaData.class);
        var cursor = new AtomicInteger(-1);
        when(metadata.getColumnCount()).thenReturn(rows.isEmpty() ? 1 : rows.get(0).size());
        when(result.getMetaData()).thenReturn(metadata);
        when(result.next()).thenAnswer(call -> cursor.incrementAndGet() < rows.size());
        when(result.getString(anyInt())).thenAnswer(call -> {
            var value = rows.get(cursor.get()).get((int) call.getArgument(0) - 1);
            return value == null ? null : value.toString();
        });
        when(result.getLong(anyInt())).thenAnswer(call ->
                ((Number) rows.get(cursor.get()).get((int) call.getArgument(0) - 1)).longValue());
        when(result.getInt(anyInt())).thenAnswer(call ->
                ((Number) rows.get(cursor.get()).get((int) call.getArgument(0) - 1)).intValue());
        return result;
    }
}
