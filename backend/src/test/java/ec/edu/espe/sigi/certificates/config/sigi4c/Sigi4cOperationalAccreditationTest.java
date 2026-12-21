/**
 * Archivo: Sigi4cOperationalAccreditationTest.java. Modulo: certificados.
 * Ensaya acreditacion de solo lectura con JDBC simulado, incluida la guarda real.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class Sigi4cOperationalAccreditationTest {

    @Test
    void checksBothGuardedSessionsGrantsObjectsAndSignatureWithoutExecutingTheProcedure() throws Exception {
        var ro = new Sigi4cAccreditationJdbc(false);
        var reg = new Sigi4cAccreditationJdbc(true);
        new Sigi4cOperationalAccreditation().verify(pools(ro, reg));
        for (var session : List.of(ro, reg)) {
            assertThat(session.sql.get(0)).contains("SYS_CONTEXT", "SIGI4C_DESTINATION");
            assertThat(session.sql).allSatisfy(sql -> assertThat(sql.stripLeading()).startsWith("SELECT "));
            verify(session.connection).setReadOnly(true);
            verify(session.connection).setAutoCommit(false);
            verify(session.connection).rollback();
            verify(session.connection, never()).commit();
            verify(session.connection).close();
            verify(session.connection, never()).prepareCall(anyString());
        }
        assertThat(ro.sql.stream().filter(sql -> sql.startsWith("SELECT 1"))).hasSize(13);
        assertThat(reg.sql.stream().filter(sql -> sql.startsWith("SELECT 1"))).hasSize(2);
        assertThat(reg.sql).anySatisfy(sql -> assertThat(sql).contains("FROM ALL_ARGUMENTS"));
        assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"pdb", "user", "privilege", "role", "public", "missing-grant", "historical-grant",
            "write-grant", "grantable", "common", "duplicate-grant", "object-missing"})
    void rejectsUnapprovedReadSessionsAndNeverContinuesWithReg(String defect) throws Exception {
        var ro = new Sigi4cAccreditationJdbc(false);
        var reg = new Sigi4cAccreditationJdbc(true);
        ro.alter = (sql, rows) -> {
            if (sql.contains("SIGI4C_DESTINATION d") && List.of("pdb", "user").contains(defect)) {
                var changed = new ArrayList<>(rows.get(0));
                changed.set("pdb".equals(defect) ? 1 : 3, "pdb".equals(defect) ? "XEPDB1" : "TESIS_APP_RO");
                return List.of(changed);
            }
            if ("privilege".equals(defect) && sql.contains("SELECT PRIVILEGE")) return List.of(List.of("SELECT ANY TABLE"));
            if ("role".equals(defect) && sql.contains("SESSION_ROLES")) return List.of(List.of(1L));
            if ("public".equals(defect) && sql.contains("GRANTEE = 'PUBLIC'")) return List.of(List.of(1L));
            if (sql.contains("SELECT TABLE_SCHEMA")) {
                var changed = new ArrayList<>(rows);
                switch (defect) {
                    case "missing-grant" -> changed.remove(1);
                    case "duplicate-grant" -> changed.add(rows.get(0));
                    case "historical-grant" -> changed.add(Sigi4cAccreditationJdbc.grant("TESIS_ESPE", "PERSONA", "READ"));
                    case "write-grant" -> changed.add(Sigi4cAccreditationJdbc.grant("SIGI4C_OWNER", "PERSONA", "UPDATE"));
                    case "grantable", "common" -> {
                        var row = new ArrayList<>(rows.get(0));
                        row.set("grantable".equals(defect) ? 3 : 5, "YES");
                        changed.set(0, row);
                    }
                    default -> { }
                }
                return changed;
            }
            if ("object-missing".equals(defect) && sql.startsWith("SELECT 1")) {
                throw new org.springframework.dao.DataAccessResourceFailureException("Synthetic unavailable object");
            }
            return rows;
        };
        assertThatThrownBy(() -> new Sigi4cOperationalAccreditation().verify(pools(ro, reg)))
                .isInstanceOf(RuntimeException.class);
        verify(reg.raw, never()).getConnection();
        verify(ro.connection).close();
        assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-execute", "invalid-procedure", "invoker-rights", "wrong-arguments", "wrong-reg-user"})
    void rejectsUnapprovedRegistrationWithoutCallingTheProcedure(String defect) throws Exception {
        var ro = new Sigi4cAccreditationJdbc(false);
        var reg = new Sigi4cAccreditationJdbc(true);
        reg.alter = (sql, rows) -> {
            if ("missing-execute".equals(defect) && sql.contains("SELECT TABLE_SCHEMA")) {
                return rows.stream().filter(row -> !"EXECUTE".equals(row.get(2))).toList();
            }
            if ("invalid-procedure".equals(defect) && sql.contains("FROM ALL_OBJECTS")) return List.of(List.of(0L));
            if ("invoker-rights".equals(defect) && sql.contains("FROM ALL_PROCEDURES")) return List.of(List.of("CURRENT_USER"));
            if ("wrong-arguments".equals(defect) && sql.contains("FROM ALL_ARGUMENTS")) return List.of();
            if ("wrong-reg-user".equals(defect) && sql.contains("SIGI4C_DESTINATION d")) {
                var changed = new ArrayList<>(rows.get(0));
                changed.set(3, "SIGI4C_RO");
                return List.of(changed);
            }
            return rows;
        };
        assertThatThrownBy(() -> new Sigi4cOperationalAccreditation().verify(pools(ro, reg)))
                .isInstanceOf(RuntimeException.class);
        verify(reg.connection, never()).prepareCall(anyString());
        verify(reg.connection).close();
        assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();
    }

    @Test
    void refusesACollapsedRoRegSourceBeforeAnyConnection() {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var source = mock(javax.sql.DataSource.class);
        when(pools.read()).thenReturn(source);
        when(pools.register()).thenReturn(source);
        assertThatThrownBy(() -> new Sigi4cOperationalAccreditation().verify(pools))
                .isInstanceOf(SecurityException.class);
        verifyNoInteractions(source);
    }

    @Test
    void rejectsAmbientSynchronizationBeforeAnyConnection() throws Exception {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThatThrownBy(() -> new Sigi4cOperationalAccreditation().verify(pools))
                    .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verifyNoInteractions(pools);
    }

    static Sigi4cDataSourceConfiguration.Pools pools(Sigi4cAccreditationJdbc ro, Sigi4cAccreditationJdbc reg) {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        when(pools.read()).thenReturn(ro.protectedSource);
        when(pools.register()).thenReturn(reg.protectedSource);
        return pools;
    }
}
