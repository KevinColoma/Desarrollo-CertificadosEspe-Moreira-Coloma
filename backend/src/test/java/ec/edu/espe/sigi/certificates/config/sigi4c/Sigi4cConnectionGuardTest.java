package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Sigi4cConnectionGuardTest {

    private final Sigi4cConnectionGuard guard = new Sigi4cConnectionGuard();

    @Test
    void acceptsApprovedReadAccount() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        assertDoesNotThrow(() -> guard.verify(fixture.connection(), Sigi4cConnectionGuard.Purpose.READ));
        verify(fixture.connection()).prepareStatement(contains("SIGI4C_IDENTITY.SIGI4C_DESTINATION"));
        verify(fixture.statement()).close();
        verify(fixture.rows()).close();
    }

    @Test
    void acceptsApprovedRegistrationAccount() throws SQLException {
        var fixture = fixture("SIGI4C_REG");
        assertDoesNotThrow(() -> guard.verify(fixture.connection(), Sigi4cConnectionGuard.Purpose.REGISTER));
    }

    @Test
    void rejectsWrongAccountForPurpose() throws SQLException {
        var fixture = fixture("SIGI4C_REG");
        assertThrows(SecurityException.class,
                () -> guard.verify(fixture.connection(), Sigi4cConnectionGuard.Purpose.READ));
    }

    @Test
    void rejectsHistoricalPdb() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getString(2)).thenReturn("XEPDB1");
        assertDenied(fixture);
    }

    @Test
    void rejectsWrongService() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getString(3)).thenReturn("xepdb1");
        assertDenied(fixture);
    }

    @Test
    void rejectsOwner() throws SQLException {
        var fixture = fixture("SIGI4C_OWNER");
        assertDenied(fixture);
    }

    @Test
    void rejectsWrongCurrentSchema() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getString(5)).thenReturn("SIGI4C_OWNER");
        assertDenied(fixture);
    }

    @Test
    void rejectsProxiedConnection() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getString(6)).thenReturn("OTHER_USER");
        assertDenied(fixture);
    }

    @Test
    void rejectsOtherContainerId() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getLong(8)).thenReturn(4L);
        assertDenied(fixture);
    }

    @Test
    void rejectsWrongPdbDbid() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getLong(10)).thenReturn(2787861817L);
        assertDenied(fixture);
    }

    @Test
    void rejectsWrongPdbGuid() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getString(11)).thenReturn("234D871820650B69E0630F02000A8F6E");
        assertDenied(fixture);
    }

    @Test
    void rejectsReadOnlyPdb() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().getString(12)).thenReturn("READ ONLY");
        assertDenied(fixture);
    }

    @Test
    void rejectsNoIdentityRow() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().next()).thenReturn(false);
        assertDenied(fixture);
    }

    @Test
    void rejectsMoreThanOneIdentityRow() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.rows().next()).thenReturn(true, true);
        assertDenied(fixture);
    }

    @Test
    void failsClosedWhenTheIdentityQueryFails() throws SQLException {
        var fixture = fixture("SIGI4C_RO");
        when(fixture.statement().executeQuery()).thenThrow(new SQLException("no identity view"));
        assertThrows(SQLException.class,
                () -> guard.verify(fixture.connection(), Sigi4cConnectionGuard.Purpose.READ));
        verify(fixture.statement()).close();
    }

    private void assertDenied(Fixture fixture) {
        assertThrows(SecurityException.class,
                () -> guard.verify(fixture.connection(), Sigi4cConnectionGuard.Purpose.READ));
    }

    private static Fixture fixture(String user) throws SQLException {
        var connection = mock(Connection.class);
        var statement = mock(PreparedStatement.class);
        var rows = mock(ResultSet.class);

        when(connection.prepareStatement(contains("SIGI4C_IDENTITY.SIGI4C_DESTINATION")))
                .thenReturn(statement);
        when(statement.executeQuery()).thenReturn(rows);
        when(rows.next()).thenReturn(true, false);
        when(rows.getString(1)).thenReturn("XE");
        when(rows.getString(2)).thenReturn("SIGI4C");
        when(rows.getString(3)).thenReturn("sigi4c");
        when(rows.getString(4)).thenReturn(user);
        when(rows.getString(5)).thenReturn(user);
        when(rows.getString(6)).thenReturn(null);
        when(rows.getLong(7)).thenReturn(3L);
        when(rows.getLong(8)).thenReturn(3L);
        when(rows.getString(9)).thenReturn("SIGI4C");
        when(rows.getLong(10)).thenReturn(1920191437L);
        when(rows.getString(11)).thenReturn("61A7589F43EB011FE063020013ACF074");
        when(rows.getString(12)).thenReturn("READ WRITE");
        return new Fixture(connection, statement, rows);
    }

    private record Fixture(Connection connection, PreparedStatement statement, ResultSet rows) {
    }
}
