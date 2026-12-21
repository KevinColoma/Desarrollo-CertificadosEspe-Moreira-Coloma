
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.pool.HikariPool;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Sigi4cDataSourceConfigurationTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner()
                    .withInitializer(context -> {
                        var sources = context.getEnvironment().getPropertySources();
                        sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                        sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                    })
                    .withUserConfiguration(
                            Sigi4cDataSourceConfiguration.class);

    @Test
    void remainsDisabledByDefault() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(
                    Sigi4cDataSourceConfiguration.Pools.class);
        });
    }

    @Test
    void createsProtectedAdaptersWithoutStartingEitherPool() {
        // Intercepta un eventual arranque del pool antes de que Hikari invoque el driver.
        try (var jdbcPools = mockConstruction(HikariPool.class)) {
            enabledRunner("sigi4c").run(context -> {
                assertThat(context).hasNotFailed();
                var pools = context.getBean(Sigi4cDataSourceConfiguration.Pools.class);

                assertThat(pools.read()).isInstanceOf(VerifiedSigi4cDataSource.class);
                assertThat(pools.register()).isInstanceOf(VerifiedSigi4cDataSource.class)
                        .isNotSameAs(pools.read());
                assertThat(context).doesNotHaveBean(DataSource.class);

                new Sigi4cPersonLookup(pools);
                new Sigi4cInternalRequestReadAdapter(pools);
                new Sigi4cInternalRequestCommandAdapter(pools);
                var assembly = new Sigi4cRegistrationAssembly(
                        pools, mock(OwnResourceAccess.class), mock(InternalRequestMapper.class));
                assertThat(assembly.transactionManager().getDataSource()).isSameAs(pools.register());
            });
            assertThat(jdbcPools.constructed()).isEmpty();
        }
    }


    @ParameterizedTest
    @ValueSource(strings = {"XEPDB1", "xepdb1"})
    void rejectsHistoricalJdbcServiceBeforeStartingAPool(String service) {
        try (var dataSources = mockConstruction(HikariDataSource.class);
             var jdbcPools = mockConstruction(HikariPool.class)) {
            enabledRunner(service).run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("El destino JDBC de SIGI4C no esta autorizado.");
            });
            assertThat(dataSources.constructed()).isEmpty();
            assertThat(jdbcPools.constructed()).isEmpty();
        }
    }


    @Test
    void rejectsIncompleteConfiguration() {
        runner.withPropertyValues(
                "sigi4c.enabled=true"
        ).run(context -> {
            assertThat(context).hasFailed();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"host", "port", "service", "all"})
    void rejectsMissingAuthorizationBeforeConstructingPools(String missing) {
        var configured = runner.withPropertyValues(
                "sigi4c.enabled=true",
                "sigi4c.jdbc-url=jdbc:oracle:thin:@//example.invalid:15432/sigi4c");
        if (!"host".equals(missing) && !"all".equals(missing)) {
            configured = configured.withPropertyValues("sigi4c.authorized-destination.host=example.invalid");
        }
        if (!"port".equals(missing) && !"all".equals(missing)) {
            configured = configured.withPropertyValues("sigi4c.authorized-destination.port=15432");
        }
        if (!"service".equals(missing) && !"all".equals(missing)) {
            configured = configured.withPropertyValues("sigi4c.authorized-destination.service=sigi4c");
        }
        // Sin credenciales: debe fallar por autorizacion antes de solicitarlas.
        try (var dataSources = mockConstruction(HikariDataSource.class);
             var jdbcPools = mockConstruction(HikariPool.class)) {
            configured.run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).hasRootCauseMessage(
                        "Falta configuracion obligatoria: sigi4c.authorized-destination."
                                + ("all".equals(missing) ? "host" : missing));
            });
            assertThat(dataSources.constructed()).isEmpty();
            assertThat(jdbcPools.constructed()).isEmpty();
        }
    }

    @ParameterizedTest
    @CsvSource({
            "other.invalid,15432,sigi4c",
            "example.invalid,15433,sigi4c",
            "example.invalid,15432,other",
            "example.invalid,15432,XEPDB1"
    })
    void rejectsDestinationMismatchBeforeConstructingPools(String host, String port, String service) {
        try (var dataSources = mockConstruction(HikariDataSource.class);
             var jdbcPools = mockConstruction(HikariPool.class)) {
            authorizedRunner().withPropertyValues(
                    "sigi4c.jdbc-url=jdbc:oracle:thin:@//" + host + ":" + port + "/" + service)
                    .run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(context.getStartupFailure())
                                .hasRootCauseMessage("El destino JDBC de SIGI4C no esta autorizado.");
                    });
            assertThat(dataSources.constructed()).isEmpty();
            assertThat(jdbcPools.constructed()).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:oracle:thin:@//example.invalid:15432/sigi4c?user=other",
            "jdbc:oracle:thin:@//example.invalid:15432/sigi4c;parameter=value",
            "jdbc:oracle:thin:@example.invalid:15432:sigi4c",
            "jdbc:oracle:thin:@(DESCRIPTION=(ADDRESS=(PROTOCOL=TCP)(HOST=example.invalid)(PORT=15432))(CONNECT_DATA=(SERVICE_NAME=sigi4c)))"
    })
    void rejectsAlternateSyntaxBeforeConstructingPools(String url) {
        try (var dataSources = mockConstruction(HikariDataSource.class);
             var jdbcPools = mockConstruction(HikariPool.class)) {
            authorizedRunner().withPropertyValues("sigi4c.jdbc-url=" + url).run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                        .hasRootCauseMessage("El destino JDBC de SIGI4C no esta autorizado.");
            });
            assertThat(dataSources.constructed()).isEmpty();
            assertThat(jdbcPools.constructed()).isEmpty();
        }
    }

    @Test
    void bothPoolsUseTheSameApprovedUrlAndRetainPostConnectionGuards() throws SQLException {
        try (var dataSources = mockConstruction(HikariDataSource.class);
             var guards = mockConstruction(Sigi4cConnectionGuard.class);
             var jdbcPools = mockConstruction(HikariPool.class)) {
            authorizedRunner().run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(dataSources.constructed()).hasSize(2);
                assertThat(guards.constructed()).hasSize(2);
                var ro = dataSources.constructed().get(0);
                var reg = dataSources.constructed().get(1);
                for (var dataSource : dataSources.constructed()) {
                    verify(dataSource).setJdbcUrl("jdbc:oracle:thin:@//example.invalid:15432/sigi4c");
                }
                verify(ro).setUsername("SIGI4C_RO");
                verify(reg).setUsername("SIGI4C_REG");

                var pools = context.getBean(Sigi4cDataSourceConfiguration.Pools.class);
                var roConnection = mock(Connection.class);
                var regConnection = mock(Connection.class);
                when(ro.getConnection()).thenReturn(roConnection);
                when(reg.getConnection()).thenReturn(regConnection);
                assertThat(pools.read().getConnection()).isSameAs(roConnection);
                assertThat(pools.register().getConnection()).isSameAs(regConnection);
                verify(guards.constructed().get(0)).verify(roConnection, Sigi4cConnectionGuard.Purpose.READ);
                verify(guards.constructed().get(1)).verify(regConnection, Sigi4cConnectionGuard.Purpose.REGISTER);

                doThrow(new SecurityException("Identidad Oracle SIGI4C no autorizada."))
                        .when(guards.constructed().get(1))
                        .verify(regConnection, Sigi4cConnectionGuard.Purpose.REGISTER);
                assertThatThrownBy(() -> pools.register().getConnection()).isInstanceOf(SecurityException.class);
                verify(regConnection).close();
            });
            assertThat(jdbcPools.constructed()).isEmpty();
        }
    }

    private ApplicationContextRunner enabledRunner(String service) {
        return authorizedRunner().withPropertyValues(
                "sigi4c.jdbc-url=jdbc:oracle:thin:@//example.invalid:15432/" + service);
    }

    private ApplicationContextRunner authorizedRunner() {
        return runner.withPropertyValues(
                "sigi4c.enabled=true",
                "sigi4c.jdbc-url=jdbc:oracle:thin:@//example.invalid:15432/sigi4c",
                "sigi4c.authorized-destination.host=example.invalid",
                "sigi4c.authorized-destination.port=15432",
                "sigi4c.authorized-destination.service=sigi4c",
                "sigi4c.ro.password=test_placeholder_ro",
                "sigi4c.reg.password=test_placeholder_reg");
    }
}
