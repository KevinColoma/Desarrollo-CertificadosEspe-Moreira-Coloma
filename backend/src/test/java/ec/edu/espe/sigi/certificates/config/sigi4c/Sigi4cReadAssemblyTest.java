package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapperImpl;
import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class Sigi4cReadAssemblyTest {

    private static final InternalRequestSearch DEFAULT = new InternalRequestSearch(null, 0, 20);

    @BeforeEach
    void authenticate() {
        authenticate(7101);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void constructsOnlyFromProtectedReadWithoutOpeningConnectionsOrAccessingReg() {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var read = mock(VerifiedSigi4cDataSource.class);
        when(pools.read()).thenReturn(read);
        var assembly = new Sigi4cReadAssembly(pools, new OwnResourceAccess(), mapper());
        assertThat(assembly.service()).isNotNull();
        assertThat(assembly.transactionManager().getDataSource()).isSameAs(read);
        verify(pools).read();
        verifyNoMoreInteractions(pools);
        verifyNoInteractions(read);
    }

    @Test
    void listsCountsAndMapsInsideOneReadOnlyRoTransactionAndReadsBothCertificateCases() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var ro = spy(store.read);
            var mapper = spy(mapper());
            doAnswer(call -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
                assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                        .isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
                assertThat(TransactionSynchronizationManager.hasResource(ro)).isTrue();
                assertThat(TransactionSynchronizationManager.hasResource(store.register)).isFalse();
                return call.callRealMethod();
            }).when(mapper).toResponse(any(InternalRequestRow.class));
            var assembly = new Sigi4cReadAssembly(ro, new OwnResourceAccess(), mapper);
            var page = assembly.service().list(DEFAULT);
            assertThat(page.totalElements()).isEqualTo(2);
            assertThat(page.items()).extracting(row -> row.requestId()).containsExactly(9102L, 9101L);
            verify(ro, times(1)).getConnection(); // Pagina y COUNT reutilizan el mismo recurso ligado.
            assertThat(assembly.service().detail(9102).certificate()).isNull();
            var issued = assembly.service().detail(9101);
            assertThat(issued.certificate().identifier()).isEqualTo("SYNTHETIC-6A-CERT");
            assertThat(issued.requestedAt().toString()).isEqualTo("2026-01-02T10:00:00.123456-05:00");
            verify(ro, times(3)).getConnection();
            assertThat(TransactionSynchronizationManager.hasResource(ro)).isFalse();
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        }
    }

    @Test
    void isolatesOwnersForeignParticipationAndExternalDetailsWithoutHistoricalSchema() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var service = new Sigi4cReadAssembly(store.read, new OwnResourceAccess(), mapper()).service();
            assertThat(service.list(new InternalRequestSearch(8201L, 0, 20)).totalElements()).isZero();
            assertThat(service.list(new InternalRequestSearch(8103L, 0, 20)).items()).isEmpty();
            for (long id : List.of(9201L, 9103L, 9999L)) {
                assertThatThrownBy(() -> service.detail(id)).isInstanceOf(ResourceNotFoundException.class)
                        .hasMessage("Solicitud no encontrada.");
            }
            authenticate(7202);
            assertThat(service.list(DEFAULT).items()).extracting(row -> row.requestId()).containsExactly(9201L);
            assertThatThrownBy(() -> service.detail(9101)).isInstanceOf(ResourceNotFoundException.class);
            assertThat(new JdbcTemplate(store.owner).queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'TESIS_ESPE'", Long.class)).isZero();
        }
    }

    @Test
    void propagatesConnectionFailureWithoutFallbackToReg() throws SQLException {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var read = mock(DataSource.class);
        when(pools.read()).thenReturn(read);
        when(read.getConnection()).thenThrow(new SQLException("Synthetic RO unavailable"));
        var assembly = new Sigi4cReadAssembly(pools, new OwnResourceAccess(), mapper());
        assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                .isInstanceOf(CannotCreateTransactionException.class).hasRootCauseInstanceOf(SQLException.class);
        verify(pools).read();
        verifyNoMoreInteractions(pools);
        verify(read).getConnection();
    }

    @Test
    void rollsBackAndPropagatesSqlFailureInsteadOfAnEmptyPage() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            new JdbcTemplate(store.owner).execute("DROP VIEW SIGI4C_OWNER.V_RO_SOLICITUD_INTERNA");
            var connection = spy(store.read.getConnection());
            var ro = mock(DataSource.class);
            when(ro.getConnection()).thenReturn(connection);
            var assembly = new Sigi4cReadAssembly(ro, new OwnResourceAccess(), mapper());
            assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                    .isInstanceOf(org.springframework.jdbc.BadSqlGrammarException.class);
            verify(connection).rollback();
            verify(connection).close();
            assertThat(TransactionSynchronizationManager.hasResource(ro)).isFalse();
        }
    }

    @Test
    void retainsTheOracleIdentityGuardBeforeAnyBusinessQuery() throws SQLException {
        var raw = mock(DataSource.class);
        var connection = mock(Connection.class);
        when(raw.getConnection()).thenReturn(connection);
        var guard = mock(Sigi4cConnectionGuard.class);
        doThrow(new SecurityException("Synthetic destination rejected")).when(guard)
                .verify(connection, Sigi4cConnectionGuard.Purpose.READ);
        var protectedRead = new VerifiedSigi4cDataSource(raw, Sigi4cConnectionGuard.Purpose.READ, guard);
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        when(pools.read()).thenReturn(protectedRead);
        var assembly = new Sigi4cReadAssembly(pools, new OwnResourceAccess(), mapper());
        assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                .isInstanceOf(CannotCreateTransactionException.class).hasRootCauseInstanceOf(SecurityException.class);
        verify(guard).verify(connection, Sigi4cConnectionGuard.Purpose.READ);
        verify(connection).close();
        verify(connection, never()).prepareStatement(any(String.class));
        verify(pools, never()).register();
    }

    @ParameterizedTest
    @ValueSource(strings = {"JPA", "REG"})
    void refusesAnAmbientTransactionBeforeOpeningRoAndLeavesTheOuterManagerIntact(String kind) throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var ro = spy(store.read);
            var assembly = new Sigi4cReadAssembly(ro, new OwnResourceAccess(), mapper());
            EntityTransaction jpaTransaction = mock(EntityTransaction.class);
            PlatformTransactionManager outer;
            if ("JPA".equals(kind)) {
                var factory = mock(EntityManagerFactory.class);
                var entityManager = mock(EntityManager.class);
                when(factory.createEntityManager()).thenReturn(entityManager);
                when(entityManager.isOpen()).thenReturn(true);
                when(entityManager.getTransaction()).thenReturn(jpaTransaction);
                when(jpaTransaction.isActive()).thenReturn(true);
                outer = new JpaTransactionManager(factory);
            } else {
                outer = new JdbcTransactionManager(store.register);
            }
            new TransactionTemplate(outer).execute(status -> {
                assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                        .isInstanceOf(IllegalTransactionStateException.class)
                        .hasMessage("SIGI4C read assembly requires an independent transaction boundary.");
                assertThat(status.isRollbackOnly()).isFalse();
                return null;
            });
            verifyNoInteractions(ro);
            if ("JPA".equals(kind)) {
                verify(jpaTransaction).begin();
                verify(jpaTransaction).commit();
            }
        }
    }

    @Test
    void refusesAmbientSynchronizationBeforeOpeningRo() {
        var ro = mock(DataSource.class);
        var assembly = new Sigi4cReadAssembly(ro, new OwnResourceAccess(), mapper());
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThatThrownBy(() -> assembly.service().detail(9101)).isInstanceOf(IllegalTransactionStateException.class);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verifyNoInteractions(ro);
    }

    @Test
    void doesNotAcquireHistoricalTransactionsWhenExposedToAnnotationBasedSpringConfiguration() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var assembly = new Sigi4cReadAssembly(store.read, new OwnResourceAccess(), mapper());
            var historicalManager = mock(JpaTransactionManager.class);
            var historicalRepository = mock(InternalRequestQueryRepository.class);
            new ApplicationContextRunner()
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("sigi4c-read-assembly-only-test"))
                    .withUserConfiguration(AnnotationTransactions.class)
                    .withBean("transactionManager", PlatformTransactionManager.class, () -> historicalManager)
                    .withBean(InternalRequestQueryRepository.class, () -> historicalRepository)
                    .withBean(InternalRequestQueryService.class, assembly::service)
                    .run(context -> {
                        assertThat(context).hasNotFailed().hasSingleBean(PlatformTransactionManager.class);
                        assertThat(context.getBean(PlatformTransactionManager.class)).isSameAs(historicalManager);
                        var service = context.getBean(InternalRequestQueryService.class);
                        assertThat(service).isSameAs(assembly.service());
                        assertThat(service.list(DEFAULT).totalElements()).isEqualTo(2);
                        // Spring invoca el ciclo de vida del bean, pero nunca lo usa para estas transacciones.
                        verify(historicalManager, never()).getTransaction(any());
                        verify(historicalManager, never()).commit(any());
                        verify(historicalManager, never()).rollback(any());
                        verifyNoInteractions(historicalRepository);
                    });
        }
    }

    @Test
    void preservesOwnerPermissionCheckInTheExistingService() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            SecurityContextHolder.clearContext();
            var service = new Sigi4cReadAssembly(store.read, new OwnResourceAccess(), mapper()).service();
            assertThatThrownBy(() -> service.detail(9101)).isInstanceOf(AccessDeniedException.class);
        }
    }

    private static InternalRequestMapper mapper() {
        var mapper = new InternalRequestMapperImpl();
        ReflectionTestUtils.invokeMethod(mapper, "configureBusinessZone", "America/Guayaquil");
        return mapper;
    }

    private static void authenticate(long id) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new MockPrincipal("synthetic", id, "Synthetic", List.of("DOCENTE")), null,
                List.of(new SimpleGrantedAuthority(VIEW_OWN_INTERNAL_REQUESTS.name()))));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Profile("sigi4c-read-assembly-only-test")
    @EnableTransactionManagement
    static class AnnotationTransactions {
    }
}
