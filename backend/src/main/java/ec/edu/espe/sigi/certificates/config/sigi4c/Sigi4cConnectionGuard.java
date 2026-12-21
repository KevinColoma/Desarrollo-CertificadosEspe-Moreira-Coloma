package ec.edu.espe.sigi.certificates.config.sigi4c;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Verifica la identidad de una conexion JDBC ya abierta contra la PDB de laboratorio.
 *
 * No crea conexiones, no modifica la sesion y no se registra como bean de Spring.
 * El futuro adaptador de DataSource debera invocarlo en CADA prestamo de conexion
 * y no permitir que una consulta de negocio use una conexion sin verificar.
 */
public final class Sigi4cConnectionGuard {

    public enum Purpose {
        READ("SIGI4C_RO"), REGISTER("SIGI4C_REG");

        private final String username;

        Purpose(String username) {
            this.username = username;
        }
    }

    private static final long EXPECTED_PDB_DBID = 1920191437L;
    private static final String EXPECTED_PDB_GUID = "61A7589F43EB011FE063020013ACF074";
    private static final String DENIED = "Identidad Oracle SIGI4C no autorizada.";

    // La vista esta concedida con READ a RO y REG; no requiere acceso JDBC a SYS.V_$PDBS.
    private static final String IDENTITY_SQL = """
            SELECT SYS_CONTEXT('USERENV', 'DB_UNIQUE_NAME'),
                   SYS_CONTEXT('USERENV', 'CON_NAME'),
                   SYS_CONTEXT('USERENV', 'SERVICE_NAME'),
                   SYS_CONTEXT('USERENV', 'SESSION_USER'),
                   SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA'),
                   SYS_CONTEXT('USERENV', 'PROXY_USER'),
                   TO_NUMBER(SYS_CONTEXT('USERENV', 'CON_ID')),
                   d.con_id, d.pdb_name, d.pdb_dbid, d.pdb_guid, d.open_mode
              FROM SIGI4C_IDENTITY.SIGI4C_DESTINATION d
            """;

    public void verify(Connection connection, Purpose purpose) throws SQLException {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(purpose, "purpose");

        try (PreparedStatement statement = connection.prepareStatement(IDENTITY_SQL);
             ResultSet rows = statement.executeQuery()) {
            if (!rows.next()) {
                deny();
            }

            boolean approved = equalsIgnoreCase("XE", rows.getString(1))
                    && equalsIgnoreCase("SIGI4C", rows.getString(2))
                    && equalsIgnoreCase("sigi4c", rows.getString(3))
                    && equalsIgnoreCase(purpose.username, rows.getString(4))
                    && equalsIgnoreCase(purpose.username, rows.getString(5))
                    && rows.getString(6) == null
                    && rows.getLong(7) > 2L
                    && rows.getLong(7) == rows.getLong(8)
                    && equalsIgnoreCase("SIGI4C", rows.getString(9))
                    && rows.getLong(10) == EXPECTED_PDB_DBID
                    && equalsIgnoreCase(EXPECTED_PDB_GUID, rows.getString(11))
                    && equalsIgnoreCase("READ WRITE", rows.getString(12));

            // La vista certificada debe producir exactamente una fila.
            if (!approved || rows.next()) {
                deny();
            }
        }
    }

    private static boolean equalsIgnoreCase(String expected, String actual) {
        return actual != null && expected.equalsIgnoreCase(actual);
    }

    private static void deny() {
        // No registrar SQL, credenciales ni valores devueltos por una sesion rechazada.
        throw new SecurityException(DENIED);
    }
}
