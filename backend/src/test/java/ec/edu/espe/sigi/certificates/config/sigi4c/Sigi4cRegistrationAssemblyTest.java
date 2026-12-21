
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cRegistrationAssemblyTest {

    @ParameterizedTest
    @ValueSource(strings = {"JPA", "REG", "RO"})
    void rejectsForeignTransactionBeforePermissionChecksOrRegistrationConnection(String source) throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var registration = mock(DataSource.class);
            var access = mock(OwnResourceAccess.class);
            var assembly = new Sigi4cRegistrationAssembly(registration, access, mock(InternalRequestMapper.class));
            PlatformTransactionManager outer;
            var transaction = mock(EntityTransaction.class);
            if ("JPA".equals(source)) {
                var factory = mock(EntityManagerFactory.class);
                var em = mock(EntityManager.class);
                when(factory.createEntityManager()).thenReturn(em);
                when(em.isOpen()).thenReturn(true);
                when(em.getTransaction()).thenReturn(transaction);
                when(transaction.isActive()).thenReturn(true);
                outer = new JpaTransactionManager(factory);
            } else {
                outer = new JdbcTransactionManager("REG".equals(source) ? store.register : store.read);
            }
            new TransactionTemplate(outer).executeWithoutResult(status -> {
                assertThatThrownBy(() -> assembly.service().register(8104))
                        .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
                assertThat(status.isRollbackOnly()).isFalse();
            });
            verifyNoInteractions(registration, access);
            if ("JPA".equals(source)) verify(transaction).commit();
        }
    }

    @Test
    void rejectsAmbientSynchronizationBeforeAnyRegistrationConnection() {
        var registration = mock(DataSource.class);
        var assembly = new Sigi4cRegistrationAssembly(registration,
                mock(OwnResourceAccess.class), mock(InternalRequestMapper.class));
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThatThrownBy(() -> assembly.service().register(8104))
                    .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verifyNoInteractions(registration);
    }

    @Test
    void assemblesWithoutOpeningConnections()
            throws SQLException {

        DataSource datasource = mock(DataSource.class);

        var assembly = new Sigi4cRegistrationAssembly(
                datasource,
                mock(OwnResourceAccess.class),
                mock(InternalRequestMapper.class));

        assertThat(assembly.service()).isNotNull();

        assertThat(assembly.transactionManager().getDataSource())
                .isSameAs(datasource);

        verifyNoInteractions(datasource);
    }

    @Test
    void rollsBackUnsuccessfulTransaction() {

        String database = "regtx_"
                + UUID.randomUUID().toString().replace("-", "");

        DataSource datasource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + database
                        + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                "sa", "");

        var jdbc = new JdbcTemplate(datasource);

        jdbc.execute("""
                CREATE TABLE TX_EVIDENCE (
                    id BIGINT PRIMARY KEY
                )
                """);

        var assembly = new Sigi4cRegistrationAssembly(
                datasource,
                mock(OwnResourceAccess.class),
                mock(InternalRequestMapper.class));

        var transaction = new TransactionTemplate(
                assembly.transactionManager());

        assertThatThrownBy(() -> transaction.execute(status -> {
            jdbc.update("INSERT INTO TX_EVIDENCE VALUES (1)");
            throw new IllegalStateException("Rollback de prueba");
        })).isInstanceOf(IllegalStateException.class);

        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM TX_EVIDENCE",
                Long.class);

        assertThat(count).isZero();
    }

    @Test
    void commitsSuccessfulTransaction() {

        String database = "regcommit_"
                + UUID.randomUUID().toString().replace("-", "");

        DataSource datasource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + database
                        + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                "sa", "");

        var jdbc = new JdbcTemplate(datasource);

        jdbc.execute("""
                CREATE TABLE TX_EVIDENCE (
                    id BIGINT PRIMARY KEY
                )
                """);

        var assembly = new Sigi4cRegistrationAssembly(
                datasource,
                mock(OwnResourceAccess.class),
                mock(InternalRequestMapper.class));

        var transaction = new TransactionTemplate(
                assembly.transactionManager());

        transaction.execute(status -> {
            jdbc.update("INSERT INTO TX_EVIDENCE VALUES (1)");
            return null;
        });

        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM TX_EVIDENCE",
                Long.class);

        assertThat(count).isEqualTo(1L);
    }
}
