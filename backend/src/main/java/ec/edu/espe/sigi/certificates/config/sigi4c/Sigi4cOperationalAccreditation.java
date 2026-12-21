/**
 * Archivo: Sigi4cOperationalAccreditation.java. Modulo: certificados.
 * Acredita sesiones y catalogo Oracle por lectura, sin ejecutar el procedimiento de alta.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Solo invocacion explicita desde la preparacion no-web; nunca un healthcheck automatico. */
final class Sigi4cOperationalAccreditation {

    static final List<String> READ_TABLES = List.of("PERSONA", "ROL", "PERSONA_ROL",
            "PROYECTO_INVESTIGACION", "ACTIVIDAD_CERTIFICABLE", "ACTIVIDAD_PROYECTO", "LIBRO",
            "PUBLICACION", "GRUPO_INVESTIGACION", "RED_INVESTIGACION", "PARTICIPACION", "PARTICIPACION_FUNCION");
    static final List<String> REGISTER_VIEWS = List.of("V_REG_PARTICIPACION", "V_REG_SOLICITUD_PREVIA");

    void verify(Sigi4cDataSourceConfiguration.Pools pools) {
        requireIndependentBoundary();
        var ro = pools.read();
        var reg = pools.register();
        require(ro != null && reg != null && ro != reg);
        verify(ro, false);
        verify(reg, true);
    }

    private void verify(DataSource source, boolean registration) {
        var transaction = new TransactionTemplate(new JdbcTransactionManager(source));
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.setReadOnly(true);
        transaction.setTimeout(30);
        var jdbc = new JdbcTemplate(source);
        jdbc.setQueryTimeout(5);
        // Pools entrega siempre el wrapper Verified: su guarda acredita PDB/usuario ANTES de estos SELECT.
        transaction.executeWithoutResult(status -> {
            status.setRollbackOnly(); // Incluso una comprobacion satisfactoria termina sin commit.
            require(jdbc.queryForList("SELECT PRIVILEGE FROM SESSION_PRIVS", String.class)
                    .equals(List.of("CREATE SESSION")));
            require(jdbc.queryForObject("SELECT COUNT(*) FROM SESSION_ROLES", Long.class) == 0L);
            verifyGrants(jdbc, registration);
            require(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM ALL_TAB_PRIVS
                    WHERE GRANTEE = 'PUBLIC'
                      AND TABLE_SCHEMA IN ('SIGI4C_OWNER', 'SIGI4C_IDENTITY', 'TESIS_ESPE')
                    """, Long.class) == 0L);
            var objects = registration ? REGISTER_VIEWS : READ_TABLES;
            for (String object : objects) {
                available(jdbc, object);
            }
            if (registration) {
                verifyProcedure(jdbc);
            } else {
                available(jdbc, "V_RO_SOLICITUD_INTERNA");
            }
        });
    }

    private static void available(JdbcTemplate jdbc, String object) {
        // Los nombres solo proceden de las listas cerradas anteriores; no hay SQL de negocio duplicado.
        jdbc.query("SELECT 1 FROM SIGI4C_OWNER." + object + " WHERE 1 = 0",
                (org.springframework.jdbc.core.RowCallbackHandler) row -> { });
    }

    private static void verifyGrants(JdbcTemplate jdbc, boolean registration) {
        var expected = new HashSet<Grant>();
        expected.add(new Grant("SIGI4C_IDENTITY", "SIGI4C_DESTINATION", "READ"));
        if (registration) {
            REGISTER_VIEWS.forEach(name -> expected.add(new Grant("SIGI4C_OWNER", name, "READ")));
            expected.add(new Grant("SIGI4C_OWNER", "REGISTRAR_INTERNA", "EXECUTE"));
        } else {
            READ_TABLES.forEach(name -> expected.add(new Grant("SIGI4C_OWNER", name, "READ")));
            expected.add(new Grant("SIGI4C_OWNER", "V_RO_SOLICITUD_INTERNA", "READ"));
        }
        Set<Grant> actual = new HashSet<>();
        jdbc.query("""
                SELECT TABLE_SCHEMA, TABLE_NAME, PRIVILEGE, GRANTABLE, HIERARCHY, COMMON, INHERITED
                FROM ALL_TAB_PRIVS WHERE GRANTEE = SYS_CONTEXT('USERENV', 'SESSION_USER')
                """, (org.springframework.jdbc.core.RowCallbackHandler) row -> {
            for (int column = 4; column <= 7; column++) {
                require("NO".equals(row.getString(column)));
            }
            require(actual.add(new Grant(row.getString(1), row.getString(2), row.getString(3))));
        });
        require(actual.equals(expected));
    }

    private static void verifyProcedure(JdbcTemplate jdbc) {
        require(jdbc.queryForObject("""
                SELECT COUNT(*) FROM ALL_OBJECTS WHERE OWNER = 'SIGI4C_OWNER'
                  AND OBJECT_NAME = 'REGISTRAR_INTERNA' AND OBJECT_TYPE = 'PROCEDURE' AND STATUS = 'VALID'
                """, Long.class) == 1L);
        require(jdbc.queryForList("""
                SELECT AUTHID FROM ALL_PROCEDURES WHERE OWNER = 'SIGI4C_OWNER'
                  AND OBJECT_NAME = 'REGISTRAR_INTERNA' AND PROCEDURE_NAME IS NULL
                """, String.class).equals(List.of("DEFINER")));
        var arguments = jdbc.query("""
                SELECT ARGUMENT_NAME, POSITION, IN_OUT, DATA_TYPE, DEFAULTED, DATA_LEVEL
                FROM ALL_ARGUMENTS WHERE OWNER = 'SIGI4C_OWNER' AND OBJECT_NAME = 'REGISTRAR_INTERNA'
                  AND PACKAGE_NAME IS NULL ORDER BY SEQUENCE
                """, (row, index) -> new Argument(row.getString(1), row.getInt(2), row.getString(3),
                row.getString(4), row.getString(5), row.getInt(6)));
        require(arguments.equals(List.of(new Argument("P_PERSONA", 1, "IN", "NUMBER", "N", 0),
                new Argument("P_PARTICIPACION", 2, "IN", "NUMBER", "N", 0))));
    }

    static void requireIndependentBoundary() {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new org.springframework.transaction.IllegalTransactionStateException(
                    "SIGI4C requires an independent transaction boundary.");
        }
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new SecurityException("SIGI4C operational accreditation rejected.");
        }
    }

    private record Grant(String owner, String name, String privilege) {}
    private record Argument(String name, int position, String direction, String type, String defaulted, int level) {}
}
