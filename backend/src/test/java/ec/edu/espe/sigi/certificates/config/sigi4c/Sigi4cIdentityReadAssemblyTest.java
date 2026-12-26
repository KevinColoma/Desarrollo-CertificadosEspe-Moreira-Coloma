package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.*;

class Sigi4cIdentityReadAssemblyTest {

    @Test
    void constructsOnlyFromProtectedReadWithoutOpeningConnections() {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var ro = mock(VerifiedSigi4cDataSource.class);
        when(pools.read()).thenReturn(ro);
        var assembly = new Sigi4cIdentityReadAssembly(pools);
        assertThat(assembly.reader()).isNotNull();
        assertThat(assembly.transactionManager().getDataSource()).isSameAs(ro);
        verify(pools).read();
        verifyNoMoreInteractions(pools);
        verifyNoInteractions(ro);
    }

    @Test
    void readsAndCommitsInOneExplicitReadOnlyRoTransaction() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var realConnection = store.read.getConnection();
            // Registrar llamadas JDBC externas, no el commit interno de H2 al restaurar autoCommit.
            var connection = mock(Connection.class, delegatesTo(realConnection));
            var ro = mock(DataSource.class);
            when(ro.getConnection()).thenReturn(connection);
            doAnswer(call -> {
                var statement = spy(realConnection.prepareStatement(call.getArgument(0)));
                doAnswer(query -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                    assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
                    assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                            .isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
                    assertThat(TransactionSynchronizationManager.getResourceMap()).containsOnlyKeys(ro);
                    return query.callRealMethod();
                }).when(statement).executeQuery();
                return statement;
            }).when(connection).prepareStatement(any(String.class));
            var assembly = new Sigi4cIdentityReadAssembly(ro);
            var identity = assembly.reader().findById(7101).orElseThrow();
            assertThat(identity.roles()).containsExactly("DOCENTE");
            verify(ro).getConnection();
            verify(connection).commit();
            verify(connection).close();
            assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();
        }
    }

    @Test
    void explicitMockResolutionNeverUsesHistoricalJpaEvenWhenItIsPresent() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var assembly = new Sigi4cIdentityReadAssembly(store.read);
            var historicalManager = mock(JpaTransactionManager.class);
            var historicalService = mock(IdentityQueryService.class);
            new ApplicationContextRunner()
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("sigi4c-identity-only-test"))
                    .withUserConfiguration(AnnotationTransactions.class)
                    .withBean("transactionManager", PlatformTransactionManager.class, () -> historicalManager)
                    .withBean(IdentityQueryService.class, () -> historicalService)
                    .withBean(PersonIdentityReader.class, assembly::reader)
                    .run(context -> {
                        assertThat(context).hasNotFailed().hasSingleBean(PersonIdentityReader.class)
                                .hasSingleBean(PlatformTransactionManager.class);
                        var catalog = new MockIdentityCatalog(Map.of("synthetic", 7101L));
                        var mockIdentity = new MockIdentityService(catalog, context.getBean(PersonIdentityReader.class));
                        assertThat(mockIdentity.resolve("synthetic").orElseThrow().displayName()).isEqualTo("Carlos Alberto Andrade Vega");
                        verifyNoInteractions(historicalService);
                        verify(historicalManager, never()).getTransaction(any());
                        verify(historicalManager, never()).commit(any());
                        verify(historicalManager, never()).rollback(any());
                    });
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"REG", "RO", "JPA"})
    void rejectsAmbientTransactionsBeforeObtainingItsConnection(String origin) throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var ro = spy(store.read);
            var assembly = new Sigi4cIdentityReadAssembly(ro);
            PlatformTransactionManager outer;
            EntityTransaction jpa = mock(EntityTransaction.class);
            if ("JPA".equals(origin)) {
                var factory = mock(EntityManagerFactory.class);
                var entityManager = mock(EntityManager.class);
                when(factory.createEntityManager()).thenReturn(entityManager);
                when(entityManager.isOpen()).thenReturn(true);
                when(entityManager.getTransaction()).thenReturn(jpa);
                when(jpa.isActive()).thenReturn(true);
                outer = new JpaTransactionManager(factory);
            } else {
                outer = new JdbcTransactionManager("REG".equals(origin) ? store.register : store.read);
            }
            new TransactionTemplate(outer).execute(status -> {
                assertThatThrownBy(() -> assembly.reader().findById(7101))
                        .isInstanceOf(IllegalTransactionStateException.class)
                        .hasMessage("SIGI4C identity requires an independent transaction boundary.");
                assertThat(status.isRollbackOnly()).isFalse();
                return null;
            });
            verifyNoInteractions(ro);
            if ("JPA".equals(origin)) {
                verify(jpa).commit();
            }
        }
    }

    @Test
    void rejectsAmbientSynchronizationBeforeObtainingAConnection() {
        var ro = mock(DataSource.class);
        var assembly = new Sigi4cIdentityReadAssembly(ro);
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThatThrownBy(() -> assembly.reader().findById(7101))
                    .isInstanceOf(IllegalTransactionStateException.class);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verifyNoInteractions(ro);
    }

    @Test
    void propagatesInfrastructureErrorsWithoutFallingBackToReg() throws SQLException {
        var read = mock(DataSource.class);
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        when(pools.read()).thenReturn(read);
        when(read.getConnection()).thenThrow(new SQLException("Synthetic unavailable"));
        var assembly = new Sigi4cIdentityReadAssembly(pools);
        assertThatThrownBy(() -> assembly.reader().findById(7101)).isInstanceOf(CannotCreateTransactionException.class);
        verify(pools).read();
        verifyNoMoreInteractions(pools);
    }

    @Test
    void preservesThePostConnectionOracleGuard() throws SQLException {
        var raw = mock(DataSource.class);
        var connection = mock(Connection.class);
        var guard = mock(Sigi4cConnectionGuard.class);
        when(raw.getConnection()).thenReturn(connection);
        doThrow(new SecurityException("Synthetic destination rejected")).when(guard)
                .verify(connection, Sigi4cConnectionGuard.Purpose.READ);
        var protectedRo = new VerifiedSigi4cDataSource(raw, Sigi4cConnectionGuard.Purpose.READ, guard);
        var assembly = new Sigi4cIdentityReadAssembly(protectedRo);
        assertThatThrownBy(() -> assembly.reader().findById(7101)).isInstanceOf(CannotCreateTransactionException.class)
                .hasRootCauseInstanceOf(SecurityException.class);
        verify(guard).verify(connection, Sigi4cConnectionGuard.Purpose.READ);
        verify(connection).close();
        verify(connection, never()).prepareStatement(any(String.class));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Profile("sigi4c-identity-only-test")
    @EnableTransactionManagement
    static class AnnotationTransactions {
    }
}
