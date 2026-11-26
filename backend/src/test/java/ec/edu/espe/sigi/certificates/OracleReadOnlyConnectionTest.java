/**
 * Archivo: OracleReadOnlyConnectionTest.java. Modulo: certificados.
 * Comprueba por JDBC el destino y los permisos de lectura sobre el modelo V2.
 * Solo se habilita mediante la tarea optativa y no inicia Spring Boot.
 */
package ec.edu.espe.sigi.certificates;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.StandardEnvironment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@Tag("oracle-read-only")
@EnabledIfSystemProperty(named = "tesis.oracle.read-only-test", matches = "true")
class OracleReadOnlyConnectionTest {

    private static final String SCHEMA = "TESIS_ESPE";
    private static final Set<String> DISALLOWED_USERS = Set.of(SCHEMA, "CERTIFICADOS", "SYS", "SYSTEM");
    private static final Set<String> EXPECTED_TABLES = Set.of(
            "ACTIVIDAD_CERTIFICABLE", "ACTIVIDAD_PROYECTO", "CASO_ADMINISTRATIVO",
            "CERTIFICADO", "DIRECTOR_FIRMANTE", "GRUPO_INVESTIGACION", "LIBRO",
            "PARTICIPACION", "PARTICIPACION_FUNCION", "PERSONA", "PERSONA_ROL",
            "PROYECTO_INVESTIGACION", "PUBLICACION", "RED_INVESTIGACION",
            "REVISION_ADMINISTRATIVA", "ROL", "SOLICITUD_CERTIFICADO"
    );

    @Test
    void shouldReachExpectedOraclePdbAndReadV2Schema() {
        StandardEnvironment environment = new StandardEnvironment();
        ConfigDataEnvironmentPostProcessor.applyTo(environment);

        String url = requiredSetting(environment, "spring.datasource.url");
        String username = requiredSetting(environment, "spring.datasource.username");
        String password = requiredSetting(environment, "spring.datasource.password");
        String service = requiredSetting(environment, "TESIS_ORACLE_EXPECTED_SERVICE");
        String pdb = requiredSetting(environment, "TESIS_ORACLE_EXPECTED_PDB");

        assertTrue(url.startsWith("jdbc:oracle:thin:@//"),
                "Use una URL Oracle Thin por servicio, sin credenciales en la URL.");
        assertTrue(username.matches("[A-Za-z][A-Za-z0-9_$#]*")
                        && !DISALLOWED_USERS.contains(username.toUpperCase(Locale.ROOT)),
                "Use una cuenta de lectura no propietaria y sin privilegios administrativos.");
        assertFalse("CDB$ROOT".equalsIgnoreCase(pdb) || "PDB$SEED".equalsIgnoreCase(pdb),
                "El contenedor esperado debe ser la PDB de la tesis.");

        Properties credentials = new Properties();
        credentials.setProperty("user", username);
        credentials.setProperty("password", password);
        credentials.setProperty("oracle.net.CONNECT_TIMEOUT", "5000");
        credentials.setProperty("oracle.jdbc.ReadTimeout", "10000");

        try (Connection connection = DriverManager.getConnection(url, credentials)) {
            verifySession(connection, username, service, pdb);
            verifyVisibleTables(connection);
            verifyPersonReadAccess(connection);
        } catch (SQLException exception) {
            // El mensaje del driver puede contener datos de conexion; solo se muestran codigos.
            fail("Fallo la comprobacion JDBC de Oracle: SQLState "
                    + exception.getSQLState() + ", codigo Oracle " + exception.getErrorCode());
        }
    }

    private static String requiredSetting(StandardEnvironment environment, String key) {
        String value;
        try {
            value = environment.getRequiredProperty(key);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            return fail("Falta configurar " + key + ". Consulte el README del backend.");
        }
        assertFalse(value.isBlank(), () -> "El valor de " + key + " no puede estar vacio.");
        return value;
    }

    private static void verifySession(Connection connection, String username, String service, String pdb)
            throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT SYS_CONTEXT('USERENV', 'SESSION_USER'),
                            SYS_CONTEXT('USERENV', 'SERVICE_NAME'),
                            SYS_CONTEXT('USERENV', 'CON_NAME')
                     FROM DUAL
                     """)) {
            assertTrue(result.next(), "Oracle no devolvio el contexto de sesion.");
            assertTrue(username.equalsIgnoreCase(result.getString(1)),
                    "El usuario efectivo no coincide con la cuenta de lectura configurada.");
            assertTrue(service.equalsIgnoreCase(result.getString(2)),
                    "El servicio Oracle no coincide con TESIS_ORACLE_EXPECTED_SERVICE.");
            assertTrue(pdb.equalsIgnoreCase(result.getString(3)),
                    "El contenedor no coincide con TESIS_ORACLE_EXPECTED_PDB.");
        }
    }

    private static void verifyVisibleTables(Connection connection) throws SQLException {
        Set<String> missing = new TreeSet<>(EXPECTED_TABLES);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT TABLE_NAME FROM ALL_TABLES WHERE OWNER = ?")) {
            statement.setString(1, SCHEMA);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    missing.remove(result.getString(1));
                }
            }
        }
        assertTrue(missing.isEmpty(), () -> "Tablas V2 no visibles en " + SCHEMA + ": " + missing);
    }

    private static void verifyPersonReadAccess(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT ID_PERSONA FROM TESIS_ESPE.PERSONA WHERE 1 = 0")) {
            assertFalse(result.next(), "La comprobacion de permisos debe devolver cero filas.");
        }
    }
}
