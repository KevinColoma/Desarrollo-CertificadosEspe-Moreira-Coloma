/**
 * Archivo: Sigi4cOperationalPreparationTest.java. Modulo: certificados.
 * Comprueba seleccion atomica y fallo cerrado de una preparacion sin servidor HTTP.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.zaxxer.hikari.HikariDataSource;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cOperationalPreparationTest {

    @Test
    void publicPreparationUsesOneGuardedDestinationAndPublishesAllServicesOnlyAfterAccreditation() throws Exception {
        var ro = new Sigi4cAccreditationJdbc(false);
        var reg = new Sigi4cAccreditationJdbc(true);
        try (var hikari = mockConstruction(HikariDataSource.class, (pool, context) -> {
            var session = context.getCount() == 1 ? ro : reg;
            when(pool.getConnection()).thenReturn(session.connection);
        }); var servers = mockConstruction(TomcatServletWebServerFactory.class)) {
            Sigi4cPortfolioReadAssembly privatePortfolio;
            try (var ready = Sigi4cOperationalPreparation.prepare(settings(), catalog(), new OwnResourceAccess(),
                    new ParticipationRowMapper(), mock(InternalRequestMapper.class))) {
                assertThat(ready.identities()).isNotNull();
                assertThat(ready.portfolio()).isNotNull();
                assertThat(ready.tracking()).isNotNull();
                assertThat(ready.registration()).isNotNull();
                privatePortfolio = (Sigi4cPortfolioReadAssembly) ReflectionTestUtils.getField(ready, "portfolio");
                assertThat(privatePortfolio.factory().getMetamodel().getEntities()).isEmpty();
                assertThat(hikari.constructed()).hasSize(2);
                for (var pool : hikari.constructed()) {
                    verify(pool).setJdbcUrl("jdbc:oracle:thin:@//example.invalid:1521/sigi4c");
                    verify(pool).getConnection(); // Solo acreditacion: no SQL de negocio al construir.
                }
                verify(hikari.constructed().get(0)).setUsername("SIGI4C_RO");
                verify(hikari.constructed().get(1)).setUsername("SIGI4C_REG");
                assertThat(ro.sql).anySatisfy(sql -> assertThat(sql).contains("FROM SESSION_PRIVS"));
                assertThat(reg.sql).anySatisfy(sql -> assertThat(sql).contains("FROM ALL_ARGUMENTS"));
                assertThat(servers.constructed()).isEmpty();
            }
            assertThat(privatePortfolio.factory().isOpen()).isFalse();
            hikari.constructed().forEach(pool -> verify(pool).close());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"sigi4c.operational.enabled", "sigi4c.operational.read-checks-authorized",
            "sigi4c.operational.authorization-reference", "sigi4c.jdbc-url", "sigi4c.authorized-destination.host",
            "sigi4c.authorized-destination.port", "sigi4c.authorized-destination.service",
            "sigi4c.ro.password", "sigi4c.reg.password", "spring.main.web-application-type"})
    void refusesDefaultOrIncompleteConfigurationBeforeAnyPool(String missing) {
        var env = settings().withProperty(missing, "");
        assertRefusedBeforePools(env);
    }

    @Test
    void disabledByDefaultCannotConstructAnyInfrastructure() {
        assertRefusedBeforePools(new MockEnvironment());
    }

    @ParameterizedTest
    @ValueSource(strings = {"sigi4c.enabled=true", "sigi4c.demo.enabled=true", "sigi4c.test.http-sandbox.enabled=true",
            "spring.main.web-application-type=servlet", "server.address=0.0.0.0",
            "server.forward-headers-strategy=framework", "app.environment=production", "app.auth.mode=wso2",
            "management.server.port=9090", "spring.datasource.url=jdbc:unapproved",
            "spring.datasource.jndi-name=java:jdbc/historical",
            "spring.jpa.properties.hibernate.default_schema=TESIS_ESPE", "spring.config.import=optional:file:forbidden",
            "spring.profiles.include=wso2", "sigi4c.jdbc-url=jdbc:oracle:thin:@//unapproved.invalid:1521/sigi4c",
            "sigi4c.authorized-destination.service=xepdb1"})
    void refusesPartialSyntheticHistoricalAndUnapprovedModes(String entry) {
        var keyValue = entry.split("=", 2);
        assertRefusedBeforePools(settings().withProperty(keyValue[0], keyValue[1]));
    }

    @ParameterizedTest
    @ValueSource(strings = {"wso2", "mock,wso2", "mock,internal-request-sandbox", ""})
    void refusesProfilesWithoutInventingAWso2PersonMapping(String profiles) {
        var env = settings();
        env.setActiveProfiles(profiles.isEmpty() ? new String[0] : profiles.split(","));
        assertRefusedBeforePools(env);
    }

    @Test
    void failedAccreditationClosesPoolsWithoutBuildingJpaOrPublishingHttp() {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        try (var factories = mockConstruction(LocalContainerEntityManagerFactoryBean.class);
             var servers = mockConstruction(TomcatServletWebServerFactory.class)) {
            assertThatThrownBy(() -> Sigi4cOperationalPreparation.prepare(settings(), catalog(), new OwnResourceAccess(),
                    new ParticipationRowMapper(), mock(InternalRequestMapper.class), env -> pools,
                    unused -> { throw new SecurityException("SYNTHETIC_PRIVATE_DIAGNOSTIC"); }))
                    .isInstanceOf(IllegalStateException.class).hasNoCause()
                    .hasMessage("SIGI4C operational preparation failed; no services were published.");
            verify(pools).close();
            assertThat(factories.constructed()).isEmpty();
            assertThat(servers.constructed()).isEmpty();
        }
    }

    @Test
    void actualJdbcAcquisitionFailureClosesBothPoolsWithoutJpaOrHttp() throws Exception {
        try (var hikari = mockConstruction(HikariDataSource.class, (pool, context) ->
                when(pool.getConnection()).thenThrow(new java.sql.SQLException("SYNTHETIC_PRIVATE_DIAGNOSTIC", "08001")));
             var factories = mockConstruction(LocalContainerEntityManagerFactoryBean.class);
             var servers = mockConstruction(TomcatServletWebServerFactory.class)) {
            assertThatThrownBy(() -> Sigi4cOperationalPreparation.prepare(settings(), catalog(), new OwnResourceAccess(),
                    new ParticipationRowMapper(), mock(InternalRequestMapper.class)))
                    .isInstanceOf(IllegalStateException.class).hasNoCause()
                    .hasMessage("SIGI4C operational preparation failed; no services were published.");
            assertThat(hikari.constructed()).hasSize(2);
            verify(hikari.constructed().get(1), never()).getConnection();
            hikari.constructed().forEach(pool -> verify(pool).close());
            assertThat(factories.constructed()).isEmpty();
            assertThat(servers.constructed()).isEmpty();
        }
    }

    @Test
    void lateAssemblyFailureReleasesPortfolioBeforePoolsAndNeverPublishesAPartialBundle() {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        when(pools.read()).thenReturn(mock(javax.sql.DataSource.class));
        try (var portfolios = mockConstruction(Sigi4cPortfolioReadAssembly.class);
             var tracking = mockConstruction(Sigi4cReadAssembly.class, (mock, context) -> {
                 throw new IllegalStateException("Synthetic late failure");
             }); var servers = mockConstruction(TomcatServletWebServerFactory.class)) {
            assertThatThrownBy(() -> Sigi4cOperationalPreparation.prepare(settings(), catalog(), new OwnResourceAccess(),
                    new ParticipationRowMapper(), mock(InternalRequestMapper.class), env -> pools, unused -> { }))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(portfolios.constructed()).hasSize(1);
            var order = inOrder(portfolios.constructed().get(0), pools);
            order.verify(portfolios.constructed().get(0)).close();
            order.verify(pools).close();
            assertThat(servers.constructed()).isEmpty();
        }
    }

    @Test
    void closingTheBundleIsIdempotentAndPreventsAccessToEveryService() {
        var pools = mock(Sigi4cDataSourceConfiguration.Pools.class);
        when(pools.read()).thenReturn(mock(javax.sql.DataSource.class));
        when(pools.register()).thenReturn(mock(javax.sql.DataSource.class));
        var stages = new ArrayList<String>();
        var ready = Sigi4cOperationalPreparation.prepare(settings(), catalog(), new OwnResourceAccess(),
                new ParticipationRowMapper(), mock(InternalRequestMapper.class),
                env -> { stages.add("pools"); return pools; }, unused -> stages.add("accredited"));
        assertThat(stages).containsExactly("pools", "accredited");
        ready.close();
        ready.close();
        assertThatThrownBy(ready::identities).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(ready::portfolio).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(ready::tracking).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(ready::registration).isInstanceOf(IllegalStateException.class);
        verify(pools).close();
    }

    @Test
    void refusesAmbientSynchronizationBeforeBuildingPools() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertRefusedBeforePools(settings());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @SuppressWarnings("unchecked")
    private static void assertRefusedBeforePools(Environment env) {
        var factory = (Function<Environment, Sigi4cDataSourceConfiguration.Pools>) mock(Function.class);
        try (var servers = mockConstruction(TomcatServletWebServerFactory.class)) {
            assertThatThrownBy(() -> Sigi4cOperationalPreparation.prepare(env, catalog(), new OwnResourceAccess(),
                    new ParticipationRowMapper(), mock(InternalRequestMapper.class), factory, unused -> { }))
                    .isInstanceOf(RuntimeException.class);
            verifyNoInteractions(factory);
            assertThat(servers.constructed()).isEmpty();
        }
    }

    static MockEnvironment settings() {
        var env = new MockEnvironment();
        env.setActiveProfiles("mock");
        Map.of("sigi4c.operational.enabled", "true", "sigi4c.operational.read-checks-authorized", "true",
                "sigi4c.operational.authorization-reference", "SYNTHETIC-TEST-APPROVAL",
                "spring.main.web-application-type", "none", "app.auth.mode", "mock", "app.environment", "local",
                "server.address", "127.0.0.1", "server.forward-headers-strategy", "none")
                .forEach(env::setProperty);
        Map.of("sigi4c.jdbc-url", "jdbc:oracle:thin:@//example.invalid:1521/sigi4c",
                "sigi4c.authorized-destination.host", "example.invalid", "sigi4c.authorized-destination.port", "1521",
                "sigi4c.authorized-destination.service", "sigi4c", "sigi4c.ro.password", "test_placeholder_ro",
                "sigi4c.reg.password", "test_placeholder_reg").forEach(env::setProperty);
        return env;
    }

    private static MockIdentityCatalog catalog() {
        return new MockIdentityCatalog(Map.of("synthetic", 7101L));
    }
}
