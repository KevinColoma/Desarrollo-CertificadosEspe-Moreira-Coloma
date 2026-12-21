/**
 * Archivo: Sigi4cPortfolioReadAssemblyTest.java. Modulo: certificados.
 * Verifica inicializacion sin JDBC, consultas V2 y fronteras transaccionales del portafolio RO.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationStatus;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import org.hibernate.dialect.H2Dialect;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.orm.jpa.EntityManagerFactoryInfo;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_PARTICIPATIONS;
import static ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.Direction.*;
import static ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.SortField.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class Sigi4cPortfolioReadAssemblyTest {

    private static final ParticipationSearch DEFAULT = search(0, 20);

    @BeforeEach
    void authenticate() {
        authenticate(7101);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();
        assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isFalse();
    }

    @Test
    void constructsTheProductionOracleFactoryWithoutConnectionsEntitiesOrRegAndClosesOnlyItsFactory() throws Exception {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var ro = mock(VerifiedSigi4cDataSource.class);
        when(pools.read()).thenReturn(ro);
        EntityManagerFactory factory;
        try (var assembly = new Sigi4cPortfolioReadAssembly(pools, new OwnResourceAccess(), new ParticipationRowMapper())) {
            factory = assembly.factory();
            assertThat(factory.isOpen()).isTrue();
            assertThat(factory.getMetamodel().getEntities()).isEmpty();
            assertThat(((EntityManagerFactoryInfo) factory).getDataSource()).isSameAs(ro);
            assertThat(assembly.transactionManager().getDataSource()).isSameAs(ro);
            assertThat(assembly.transactionManager().getEntityManagerFactory()).isSameAs(factory);
            assertThat(factory.getProperties()).containsEntry("hibernate.dialect", "org.hibernate.dialect.OracleDialect")
                    .containsEntry("hibernate.boot.allow_jdbc_metadata_access", false)
                    .containsEntry("hibernate.hbm2ddl.auto", "none")
                    .containsEntry("jakarta.persistence.schema-generation.database.action", "none")
                    .containsEntry("jakarta.persistence.schema-generation.scripts.action", "none");
            var unit = ((EntityManagerFactoryInfo) factory).getPersistenceUnitInfo();
            assertThat(unit.getManagedClassNames()).isEmpty();
            assertThat(unit.getMappingFileNames()).isEmpty();
            assertThat(unit.excludeUnlistedClasses()).isTrue();
            assertThat(unit.getTransactionType()).isEqualTo(jakarta.persistence.spi.PersistenceUnitTransactionType.RESOURCE_LOCAL);
        }
        assertThat(factory.isOpen()).isFalse();
        verify(pools).read();
        verifyNoMoreInteractions(pools);
        verify(ro, never()).getConnection();
        verify(ro, never()).getConnection(any(), any());
    }

    @Test
    void executesAllFiveQueryFamiliesUsingOnlyRoInTwoReadOnlyTransactionsWithoutWrites() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var ro = mock(DataSource.class);
            var connections = new ArrayList<Connection>();
            when(ro.getConnection()).thenAnswer(call -> {
                var connection = mock(Connection.class, delegatesTo(store.read.getConnection()));
                connections.add(connection);
                return connection;
            });
            var statements = new ArrayList<String>();
            StatementInspector inspector = sql -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
                assertThat(TransactionSynchronizationManager.hasResource(ro)).isTrue();
                assertThat(TransactionSynchronizationManager.hasResource(store.register)).isFalse();
                assertThat(sql).startsWith("SELECT ").contains("SIGI4C_OWNER.").doesNotContain("TESIS_ESPE.", "SIGI4C_REG");
                statements.add(sql);
                return sql;
            };
            try (var assembly = local(ro, inspector)) {
                assertThat(connections).isEmpty(); // Incluso la inicializacion completa no obtiene JDBC.
                var page = assembly.service().list(DEFAULT);
                assertThat(page.totalElements()).isEqualTo(10);
                assertThat(page.items()).extracting(item -> item.participationId())
                        .containsExactly(8101L, 8102L, 8103L, 8104L, 8105L, 8106L, 8107L, 8108L, 8109L, 8110L);
                assertThat(page.items().get(3).functions()).containsExactly("Autora");
                var detail = assembly.service().detail(8108);
                assertThat(detail.functions()).extracting(Function::name).containsExactly("Autora");
                assertThat(detail.relatedProjects()).extracting(RelatedProject::projectId).containsExactly(8801L);
                assertThat(statements).hasSize(6);
                assertThat(statements.get(0)).contains("OFFSET ? ROWS FETCH NEXT ? ROWS ONLY");
                assertThat(statements.get(1)).contains("COUNT(*) AS total_count");
                assertThat(statements.get(2)).contains("PARTICIPACION_FUNCION");
                assertThat(statements.get(3)).contains("LIBRO", "PUBLICACION", "GRUPO_INVESTIGACION", "RED_INVESTIGACION");
                assertThat(statements.get(4)).contains("PARTICIPACION_FUNCION");
                assertThat(statements.get(5)).contains("ACTIVIDAD_PROYECTO");
                assertThat(TransactionSynchronizationManager.hasResource(assembly.factory())).isFalse();
            }
            verify(ro, times(2)).getConnection();
            for (var connection : connections) {
                verify(connection).setReadOnly(true);
                verify(connection).commit();
                verify(connection).close();
                verify(connection, never()).createStatement();
                verify(connection, never()).prepareCall(any(String.class));
                var sql = org.mockito.ArgumentCaptor.forClass(String.class);
                verify(connection, times(3)).prepareStatement(sql.capture());
                assertThat(sql.getAllValues()).allSatisfy(statement -> assertThat(statement).startsWith("SELECT "));
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"PROYECTO,8101", "LIBRO,8104", "PUBLICACION,8108", "GRUPO,8109", "RED,8110"})
    void preservesEveryCategoryAndItsExistingDetailMapper(String category, long id) throws Exception {
        try (var store = new Sigi4cHttpStore(); var assembly = local(store.read, null)) {
            var search = new ParticipationSearch(ParticipationCategory.valueOf(category), null, 0, 20, PARTICIPATION_ID, ASC);
            assertThat(assembly.service().list(search).items()).isNotEmpty()
                    .allSatisfy(item -> assertThat(item.category()).isEqualTo(category));
            var detail = assembly.service().detail(id);
            assertThat(detail.category()).isEqualTo(category);
            switch (category) {
                case "PROYECTO" -> {
                    assertThat(detail.directProject().projectId()).isEqualTo(8801);
                    assertThat(detail.activity()).isNull();
                    assertThat(detail.functions()).extracting(Function::name).containsExactly("Investigador");
                }
                case "LIBRO" -> {
                    assertThat(detail.activity().description()).isEqualTo("Descripcion sintetica");
                    assertThat(detail.activity().categoryDetails()).isInstanceOf(BookDetails.class);
                    assertThat(detail.relatedProjects()).isEmpty(); // Proyecto no obligatorio.
                }
                case "PUBLICACION" -> {
                    var publication = (PublicationDetails) detail.activity().categoryDetails();
                    assertThat(publication.sjr()).isEqualByComparingTo("1.25");
                    assertThat(publication.hIndex()).isEqualTo(10);
                    assertThat(detail.relatedProjects().get(0).linkObservation()).isEqualTo("Enlace sintetico opcional");
                }
                case "GRUPO" -> assertThat(detail.activity().categoryDetails()).isInstanceOf(GroupDetails.class);
                case "RED" -> assertThat(detail.activity().categoryDetails()).isInstanceOf(NetworkDetails.class);
                default -> fail("Unexpected test category");
            }
        }
    }

    @Test
    void preservesCountPagingStableOrderAndEmptyPages() throws Exception {
        try (var store = new Sigi4cHttpStore(); var assembly = local(store.read, null)) {
            var service = assembly.service();
            var page = service.list(search(1, 3));
            assertThat(page.page()).isEqualTo(1);
            assertThat(page.size()).isEqualTo(3);
            assertThat(page.totalElements()).isEqualTo(10);
            assertThat(page.totalPages()).isEqualTo(4);
            assertThat(page.items()).extracting(item -> item.participationId()).containsExactly(8104L, 8105L, 8106L);
            var empty = service.list(search(10, 3));
            assertThat(empty.items()).isEmpty();
            assertThat(empty.totalElements()).isEqualTo(10);
            var names = service.list(new ParticipationSearch(null, null, 0, 20, NAME, ASC));
            assertThat(names.items()).extracting(item -> item.name()).isSorted();
            var dates = service.list(new ParticipationSearch(null, null, 0, 20, START_DATE, DESC));
            assertThat(dates.items()).extracting(item -> item.participationId())
                    .startsWith(8101L, 8105L, 8106L, 8107L); // Empates por ID y nulos al final.
            var descending = service.list(new ParticipationSearch(null, null, 0, 2, PARTICIPATION_ID, DESC));
            assertThat(descending.items()).extracting(item -> item.participationId()).containsExactly(8110L, 8109L);
        }
    }

    @Test
    void appliesCategoryAndStatusFiltersToBothPageAndCount() throws Exception {
        try (var store = new Sigi4cHttpStore(); var assembly = local(store.read, null)) {
            new JdbcTemplate(store.owner).update(
                    "UPDATE SIGI4C_OWNER.PARTICIPACION SET estado = 'COMPLETADA' WHERE id_participacion = 8104");
            var search = new ParticipationSearch(ParticipationCategory.LIBRO, ParticipationStatus.COMPLETADA,
                    0, 2, PARTICIPATION_ID, ASC);
            var page = assembly.service().list(search);
            assertThat(page.items()).extracting(item -> item.participationId()).containsExactly(8104L);
            assertThat(page.totalElements()).isEqualTo(1);
            assertThat(page.totalPages()).isEqualTo(1);
        }
    }

    @Test
    void preservesMultipleFunctionsAndRelatedProjectsInTheirExistingOrder() throws Exception {
        try (var store = new Sigi4cHttpStore(); var assembly = local(store.read, null)) {
            var owner = new JdbcTemplate(store.owner);
            owner.update("INSERT INTO SIGI4C_OWNER.PARTICIPACION_FUNCION VALUES (8108, 'Editora', 'Otra funcion')");
            owner.update("""
                    INSERT INTO SIGI4C_OWNER.PROYECTO_INVESTIGACION (id_proyecto, nombre, estado)
                    VALUES (8802, 'Antes del proyecto integral', 'EN_EJECUCION')
                    """);
            owner.update("INSERT INTO SIGI4C_OWNER.ACTIVIDAD_PROYECTO VALUES (8902, 8802, 'Segundo enlace')");
            var detail = assembly.service().detail(8108);
            assertThat(detail.functions()).extracting(Function::name).containsExactly("Autora", "Editora");
            assertThat(detail.relatedProjects()).extracting(RelatedProject::projectId).containsExactly(8802L, 8801L);
        }
    }

    @Test
    void isolatesPeopleAndConcealsForeignDetailsWithoutAnyHistoricalSchema() throws Exception {
        try (var store = new Sigi4cHttpStore(); var assembly = local(store.read, null)) {
            assertThatThrownBy(() -> assembly.service().detail(8201)).isInstanceOf(ResourceNotFoundException.class);
            authenticate(7202);
            assertThat(assembly.service().list(DEFAULT).items()).extracting(item -> item.participationId())
                    .containsExactly(8201L, 8202L);
            assertThat(assembly.service().detail(8201).functions()).extracting(Function::name).containsExactly("Integrante");
            assertThatThrownBy(() -> assembly.service().detail(8108)).isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> assembly.service().detail(9999)).isInstanceOf(ResourceNotFoundException.class);
            assertThat(new JdbcTemplate(store.owner).queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'TESIS_ESPE'", Long.class)).isZero();
        }
    }

    @Test
    void keepsOwnerPermissionChecksInTheUnchangedService() throws Exception {
        try (var store = new Sigi4cHttpStore(); var assembly = local(store.read, null)) {
            SecurityContextHolder.clearContext();
            assertThatThrownBy(() -> assembly.service().list(DEFAULT)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> assembly.service().detail(8101)).isInstanceOf(AccessDeniedException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"REG", "JPA", "RO"})
    void refusesAmbientTransactionsBeforeAcquiringRoAndPreservesTheOuterTransaction(String origin) throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            var ro = spy(store.read);
            try (var assembly = local(ro, null)) {
                EntityTransaction jpa = mock(EntityTransaction.class);
                PlatformTransactionManager outer;
                if ("JPA".equals(origin)) {
                    var factory = mock(EntityManagerFactory.class);
                    var em = mock(EntityManager.class);
                    when(factory.createEntityManager()).thenReturn(em);
                    when(em.isOpen()).thenReturn(true);
                    when(em.getTransaction()).thenReturn(jpa);
                    when(jpa.isActive()).thenReturn(true);
                    outer = new JpaTransactionManager(factory);
                } else {
                    outer = new JdbcTransactionManager("REG".equals(origin) ? store.register : store.read);
                }
                new TransactionTemplate(outer).execute(status -> {
                    assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                            .isInstanceOf(IllegalTransactionStateException.class);
                    assertThatThrownBy(() -> assembly.service().detail(8101))
                            .isInstanceOf(IllegalTransactionStateException.class);
                    assertThat(status.isRollbackOnly()).isFalse();
                    return null;
                });
                verify(ro, never()).getConnection();
                if ("JPA".equals(origin)) {
                    verify(jpa).begin();
                    verify(jpa).commit();
                }
            }
        }
    }

    @Test
    void refusesAmbientSynchronizationBeforeAcquiringRo() throws Exception {
        var ro = mock(DataSource.class);
        try (var assembly = local(ro, null)) {
            TransactionSynchronizationManager.initSynchronization();
            try {
                assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                        .isInstanceOf(IllegalTransactionStateException.class);
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }
        verify(ro, never()).getConnection();
    }

    @Test
    void annotationBasedSpringCannotReproxyTheServiceWithTheHistoricalManager() throws Exception {
        try (var store = new Sigi4cHttpStore(); var assembly = local(store.read, null)) {
            var historicalManager = mock(JpaTransactionManager.class);
            var historicalFactory = mock(EntityManagerFactory.class);
            var historicalRepository = mock(ParticipationQueryRepository.class);
            new ApplicationContextRunner()
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("sigi4c-portfolio-only-test"))
                    .withUserConfiguration(AnnotationTransactions.class)
                    .withBean("transactionManager", PlatformTransactionManager.class, () -> historicalManager)
                    .withBean(EntityManagerFactory.class, () -> historicalFactory)
                    .withBean(ParticipationQueryRepository.class, () -> historicalRepository)
                    .withBean(ParticipationQueryService.class, assembly::service)
                    .run(context -> {
                        assertThat(context).hasNotFailed().hasSingleBean(EntityManagerFactory.class)
                                .hasSingleBean(PlatformTransactionManager.class);
                        assertThat(context.getBean(ParticipationQueryService.class)).isSameAs(assembly.service());
                        assertThat(context.getBean(ParticipationQueryService.class).list(DEFAULT).totalElements()).isEqualTo(10);
                        verify(historicalManager, never()).getTransaction(any());
                        verify(historicalManager, never()).commit(any());
                        verify(historicalManager, never()).rollback(any());
                        verify(historicalFactory, never()).createEntityManager();
                        verifyNoInteractions(historicalRepository);
                    });
        }
    }

    @Test
    void propagatesConnectionFailureWithoutFallbackOrBootstrapAccess() throws Exception {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var ro = mock(DataSource.class);
        when(pools.read()).thenReturn(ro);
        when(ro.getConnection()).thenThrow(new SQLException("Synthetic RO unavailable"));
        try (var assembly = new Sigi4cPortfolioReadAssembly(pools, new OwnResourceAccess(), new ParticipationRowMapper())) {
            verify(ro, never()).getConnection(); // Ni siquiera ante un datasource no disponible.
            assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                    .isInstanceOf(CannotCreateTransactionException.class).hasRootCauseInstanceOf(SQLException.class);
        }
        verify(pools).read();
        verifyNoMoreInteractions(pools);
    }

    @Test
    void propagatesSqlFailureRollsBackAndNeverReturnsAnEmptySuccess() throws Exception {
        try (var store = new Sigi4cHttpStore()) {
            // Solo base H2 desechable.
            new JdbcTemplate(store.owner).execute("REVOKE SELECT ON SIGI4C_OWNER.PARTICIPACION FROM SYNTHETIC_RO");
            var connection = mock(Connection.class, delegatesTo(store.read.getConnection()));
            var ro = mock(DataSource.class);
            when(ro.getConnection()).thenReturn(connection);
            try (var assembly = local(ro, null)) {
                assertThatThrownBy(() -> assembly.service().list(DEFAULT)).isInstanceOf(DataAccessException.class);
                verify(connection).rollback();
                verify(connection).close();
                verify(connection, never()).commit();
            }
        }
    }

    @Test
    void preservesPostConnectionPdbGuardBeforeBusinessSql() throws Exception {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        var raw = mock(DataSource.class);
        var connection = mock(Connection.class);
        var guard = mock(Sigi4cConnectionGuard.class);
        when(raw.getConnection()).thenReturn(connection);
        doThrow(new SecurityException("Synthetic rejected PDB")).when(guard)
                .verify(connection, Sigi4cConnectionGuard.Purpose.READ);
        when(pools.read()).thenReturn(new VerifiedSigi4cDataSource(raw, Sigi4cConnectionGuard.Purpose.READ, guard));
        try (var assembly = new Sigi4cPortfolioReadAssembly(pools, new OwnResourceAccess(), new ParticipationRowMapper())) {
            verifyNoInteractions(raw, guard);
            assertThatThrownBy(() -> assembly.service().list(DEFAULT))
                    .isInstanceOf(CannotCreateTransactionException.class).hasRootCauseInstanceOf(SecurityException.class);
        }
        verify(guard).verify(connection, Sigi4cConnectionGuard.Purpose.READ);
        verify(connection).close();
        verify(connection, never()).prepareStatement(any(String.class));
        verify(pools, never()).register();
    }

    @Test
    void closingPreventsFurtherUseWithoutClosingOrReopeningThePool() throws Exception {
        var disconnected = mock(DataSource.class);
        var assembly = local(disconnected, null);
        assembly.close();
        assembly.close();
        assertThatThrownBy(() -> assembly.service().list(DEFAULT)).isInstanceOf(CannotCreateTransactionException.class);
        verify(disconnected, never()).getConnection();
    }

    private static Sigi4cPortfolioReadAssembly local(DataSource ro, StatementInspector inspector) {
        return new Sigi4cPortfolioReadAssembly(ro, new OwnResourceAccess(), new ParticipationRowMapper(), H2Dialect.class, inspector);
    }

    private static ParticipationSearch search(int page, int size) {
        return new ParticipationSearch(null, null, page, size, PARTICIPATION_ID, ASC);
    }

    private static void authenticate(long id) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new MockPrincipal("synthetic", id, "Synthetic", List.of("DOCENTE")), null,
                List.of(new SimpleGrantedAuthority(VIEW_OWN_PARTICIPATIONS.name()))));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Profile("sigi4c-portfolio-only-test")
    @EnableTransactionManagement
    static class AnnotationTransactions {}
}
