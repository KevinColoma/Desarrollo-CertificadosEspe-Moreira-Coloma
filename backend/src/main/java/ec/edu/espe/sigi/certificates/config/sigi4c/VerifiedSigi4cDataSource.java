
package ec.edu.espe.sigi.certificates.config.sigi4c;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Objects;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.AbstractDataSource;

public final class VerifiedSigi4cDataSource extends AbstractDataSource {

    private final DataSource delegate;
    private final Sigi4cConnectionGuard.Purpose purpose;
    private final Sigi4cConnectionGuard guard;

    public VerifiedSigi4cDataSource(
            DataSource delegate,
            Sigi4cConnectionGuard.Purpose purpose) {
        this(delegate, purpose, new Sigi4cConnectionGuard());
    }

    VerifiedSigi4cDataSource(
            DataSource delegate,
            Sigi4cConnectionGuard.Purpose purpose,
            Sigi4cConnectionGuard guard) {
        this.delegate = Objects.requireNonNull(delegate);
        this.purpose = Objects.requireNonNull(purpose);
        this.guard = Objects.requireNonNull(guard);
    }

    @Override
    public Connection getConnection() throws SQLException {
        Connection connection = delegate.getConnection();

        try {
            guard.verify(connection, purpose);
            return connection;
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                connection.close();
            } catch (SQLException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    @Override
    public Connection getConnection(String username, String password)
            throws SQLException {
        throw new SQLFeatureNotSupportedException(
                "No se permiten credenciales por llamada.");
    }
}

