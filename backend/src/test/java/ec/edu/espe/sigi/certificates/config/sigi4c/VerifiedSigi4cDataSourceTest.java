
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VerifiedSigi4cDataSourceTest {

    private final DataSource delegate = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final Sigi4cConnectionGuard guard =
            mock(Sigi4cConnectionGuard.class);

    @Test
    void validatesEveryConnectionBorrow() throws SQLException {
        when(delegate.getConnection()).thenReturn(connection);

        var dataSource = new VerifiedSigi4cDataSource(
                delegate,
                Sigi4cConnectionGuard.Purpose.READ,
                guard);

        assertSame(connection, dataSource.getConnection());
        assertSame(connection, dataSource.getConnection());

        verify(guard, times(2)).verify(
                connection, Sigi4cConnectionGuard.Purpose.READ);
        verify(connection, never()).close();
    }

    @Test
    void closesConnectionWhenIdentityIsRejected()
            throws SQLException {
        when(delegate.getConnection()).thenReturn(connection);

        doThrow(new SecurityException("Acceso denegado"))
                .when(guard).verify(
                        connection,
                        Sigi4cConnectionGuard.Purpose.REGISTER);

        var dataSource = new VerifiedSigi4cDataSource(
                delegate,
                Sigi4cConnectionGuard.Purpose.REGISTER,
                guard);

        assertThrows(SecurityException.class,
                dataSource::getConnection);

        verify(connection).close();
    }

    @Test
    void closesConnectionWhenVerificationFailsWithSqlException()
            throws SQLException {
        when(delegate.getConnection()).thenReturn(connection);

        doThrow(new SQLException("Consulta de identidad fallida"))
                .when(guard).verify(
                        connection,
                        Sigi4cConnectionGuard.Purpose.READ);

        var dataSource = new VerifiedSigi4cDataSource(
                delegate,
                Sigi4cConnectionGuard.Purpose.READ,
                guard);

        assertThrows(SQLException.class,
                dataSource::getConnection);

        verify(connection).close();
    }

    @Test
    void rejectsPerCallCredentials() {
        var dataSource = new VerifiedSigi4cDataSource(
                delegate,
                Sigi4cConnectionGuard.Purpose.READ,
                guard);

        assertThrows(SQLFeatureNotSupportedException.class,
                () -> dataSource.getConnection("otro_usuario", "clave"));

        verifyNoInteractions(delegate);
    }
}

