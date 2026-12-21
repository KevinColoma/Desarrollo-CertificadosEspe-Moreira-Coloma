/**
 * Archivo: OracleConfigurationTest.java. Modulo: certificados.
 * Verifica sin red la configuracion efectiva y la ausencia de inicializadores
 * de base de datos en los perfiles del host.
 */
package ec.edu.espe.sigi.certificates;

import com.zaxxer.hikari.pool.HikariPool;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cDataSourceConfiguration;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cInternalRequestCommandAdapter;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cInternalRequestReadAdapter;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cPersonLookup;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cRegistrationAssembly;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cReadAssembly;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cInternalRequestReadRepository;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cIdentityReadAdapter;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cIdentityReadAssembly;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cPortfolioReadAssembly;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cDemoHost;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cOperationalPreparation;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.controller.certificates.CertificateController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestCommandController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestQueryController;
import ec.edu.espe.sigi.certificates.core.controller.research.ParticipationController;
import ec.edu.espe.sigi.certificates.core.model.identity.PersonRole;
import ec.edu.espe.sigi.certificates.core.model.identity.PersonRoleId;
import ec.edu.espe.sigi.certificates.core.model.research.ActivityProject;
import ec.edu.espe.sigi.certificates.core.model.research.ActivityProjectId;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationFunction;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationFunctionId;
import ec.edu.espe.sigi.certificates.core.repository.certificates.CertificateRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRoleRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.RoleRepository;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestReadRepository;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateService;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.security.MockSessionController;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.orm.jpa.EntityManagerFactoryInfo;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.ClassUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OracleConfigurationTest {

    @ParameterizedTest
    @ValueSource(strings = {"mock", "wso2"})
    void shouldDisableSchemaInitializersAndLegacyCrud(String profile) throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        contextRunner()
                .withBean(DataSource.class, () -> dataSource)
                .withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var mappings = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)
                             .getHandlerMethods().keySet();
                    var paths = mappings.stream().flatMap(mapping -> mapping.getPatternValues().stream()).toList();
                    var requestMappings = mappings.stream()
                            .filter(mapping -> mapping.getPatternValues().stream()
                                    .anyMatch(path -> path.startsWith(ApiConstants.OWN_CERTIFICATE_REQUESTS))).toList();
                    if ("wso2".equals(profile)) {
                        assertThat(context).doesNotHaveBean(MockSessionController.class)
                                 .doesNotHaveBean(ParticipationController.class)
                                 .doesNotHaveBean(InternalRequestQueryController.class);
                         assertThat(paths).noneMatch(path -> path.startsWith(ApiConstants.OWN_PARTICIPATIONS));
                         assertThat(requestMappings).isEmpty();
                    } else {
                         assertThat(context).hasSingleBean(ParticipationController.class)
                                 .hasSingleBean(InternalRequestQueryController.class);
                         assertThat(paths).contains(ApiConstants.OWN_PARTICIPATIONS,
                                 ApiConstants.OWN_PARTICIPATIONS + ApiConstants.PARTICIPATION_DETAIL);
                         assertThat(requestMappings).hasSize(2).allSatisfy(mapping ->
                                 assertThat(mapping.getMethodsCondition().getMethods()).containsExactly(RequestMethod.GET));
                         assertThat(requestMappings.stream().flatMap(mapping -> mapping.getPatternValues().stream()))
                                 .containsExactlyInAnyOrder(ApiConstants.OWN_CERTIFICATE_REQUESTS,
                                         ApiConstants.OWN_CERTIFICATE_REQUESTS + ApiConstants.CERTIFICATE_REQUEST_DETAIL);
                    }
                    var environment = context.getEnvironment();
                    assertThat(environment.getProperty("spring.datasource.url"))
                            .isEqualTo("jdbc:oracle:thin:@//example.invalid:1521/test");
                    assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("test_reader");
                    assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("test_placeholder");
                    assertThat(environment.getProperty("spring.datasource.hikari.read-only")).isEqualTo("true");
                    assertThat(environment.getProperty("spring.flyway.enabled")).isEqualTo("false");
                    assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("none");
                    assertThat(environment.getProperty("spring.sql.init.mode")).isEqualTo("never");
                    assertThat(environment.getProperty("spring.jpa.properties.hibernate.default_schema"))
                            .isEqualTo("TESIS_ESPE");

                    assertThat(ClassUtils.isPresent("org.flywaydb.core.Flyway", context.getClassLoader()))
                            .isFalse();
                     assertThat(context).doesNotHaveBean(Sigi4cDataSourceConfiguration.Pools.class)
                             .doesNotHaveBean(Sigi4cPortfolioReadAssembly.class)
                             .doesNotHaveBean(Sigi4cDemoHost.class)
                             .doesNotHaveBean("demoGuard")
                             .doesNotHaveBean(Sigi4cOperationalPreparation.ReadyServices.class)
                             .doesNotHaveBean(PersonIdentityReader.class)
                             .doesNotHaveBean("portfolioEntityManagerFactory")
                             .doesNotHaveBean("flyway")
                            .doesNotHaveBean("dataSourceScriptDatabaseInitializer")
                             .doesNotHaveBean(CertificateRepository.class)
                             .doesNotHaveBean(CertificateService.class)
                             .doesNotHaveBean(CertificateController.class)
                             .doesNotHaveBean(InternalRequestCommandController.class)
                             .doesNotHaveBean(InternalRequestCommandService.class)
                             .doesNotHaveBean(InternalRequestCommandRepository.class);
                    assertThat(context).hasSingleBean(EntityManagerFactory.class)
                            .hasSingleBean(PersonRepository.class)
                             .hasSingleBean(RoleRepository.class)
                             .hasSingleBean(PersonRoleRepository.class)
                             .hasSingleBean(ParticipationQueryRepository.class)
                            .hasSingleBean(IdentityQueryService.class);
                    var metamodel = context.getBean(EntityManagerFactory.class).getMetamodel();
                     assertThat(metamodel.getEntities()).extracting(entity -> entity.getName())
                             .containsExactlyInAnyOrder("Person", "Role", "PersonRole",
                                     "Participation", "ParticipationFunction", "ResearchProject", "ResearchActivity",
                                     "ActivityProject", "Book", "Publication", "ResearchGroup", "ResearchNetwork");
                    assertThat(metamodel.entity(PersonRole.class).getIdType().getJavaType())
                             .isEqualTo(PersonRoleId.class);
                     assertThat(metamodel.entity(ParticipationFunction.class).getIdType().getJavaType())
                             .isEqualTo(ParticipationFunctionId.class);
                     assertThat(metamodel.entity(ActivityProject.class).getIdType().getJavaType())
                             .isEqualTo(ActivityProjectId.class);
                    verify(dataSource, never()).getConnection();
                    verify(dataSource, never()).getConnection(any(), any());
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"mock", "wso2"})
    void shouldKeepHistoricalJpaAndHttpRestrictionsWhenSigi4cIsEnabled(String profile) throws SQLException {
        DataSource historicalDataSource = mock(DataSource.class);
        // Una regresión que inicie Hikari no puede llegar al driver real.
        try (var jdbcPools = mockConstruction(HikariPool.class)) {
            contextRunner()
                    .withBean(DataSource.class, () -> historicalDataSource)
                    .withPropertyValues(
                            "spring.profiles.active=" + profile,
                            "sigi4c.demo.enabled=true",
                            "sigi4c.operational.http.enabled=true",
                            "sigi4c.enabled=true",
                            "sigi4c.jdbc-url=jdbc:oracle:thin:@//example.invalid:1521/sigi4c",
                            "sigi4c.authorized-destination.host=example.invalid",
                            "sigi4c.authorized-destination.port=1521",
                            "sigi4c.authorized-destination.service=sigi4c",
                            "sigi4c.ro.password=test_placeholder_ro",
                            "sigi4c.reg.password=test_placeholder_reg")
                    .run(context -> {
                        assertThat(context).hasNotFailed()
                                .doesNotHaveBean("portfolioEntityManagerFactory")
                                .hasSingleBean(Sigi4cDataSourceConfiguration.Pools.class)
                                .hasSingleBean(EntityManagerFactory.class)
                                .hasSingleBean(JpaTransactionManager.class)
                                .hasSingleBean(PersonRepository.class)
                                .hasSingleBean(ParticipationQueryRepository.class)
                                .hasSingleBean(InternalRequestQueryRepository.class)
                                .hasSingleBean(InternalRequestReadRepository.class)
                                .doesNotHaveBean(Sigi4cPersonLookup.class)
                                .doesNotHaveBean(Sigi4cInternalRequestReadAdapter.class)
                                .doesNotHaveBean(Sigi4cInternalRequestCommandAdapter.class)
                                .doesNotHaveBean(Sigi4cRegistrationAssembly.class)
                                .doesNotHaveBean(Sigi4cReadAssembly.class)
                                .doesNotHaveBean(Sigi4cInternalRequestReadRepository.class)
                                .doesNotHaveBean(Sigi4cIdentityReadAdapter.class)
                                .doesNotHaveBean(Sigi4cIdentityReadAssembly.class)
                                .doesNotHaveBean(Sigi4cPortfolioReadAssembly.class)
                                .doesNotHaveBean(Sigi4cDemoHost.class)
                                .doesNotHaveBean("demoGuard")
                                .doesNotHaveBean("operationalRequestGate")
                                .doesNotHaveBean(Sigi4cOperationalPreparation.ReadyServices.class)
                                .doesNotHaveBean(PersonIdentityReader.class)
                                .doesNotHaveBean(InternalRequestCommandRepository.class)
                                .doesNotHaveBean(InternalRequestCommandService.class)
                                .doesNotHaveBean(InternalRequestCommandController.class);

                        var jpaFactory = context.getBean(EntityManagerFactory.class);
                        assertThat(context.getBean(InternalRequestReadRepository.class))
                                .isSameAs(context.getBean(InternalRequestQueryRepository.class));
                        var jpaManager = context.getBean(JpaTransactionManager.class);
                        assertThat(context.getBeansOfType(DataSource.class).values())
                                .containsExactly(historicalDataSource);
                        assertThat(context.getBeansOfType(PlatformTransactionManager.class).values())
                                .containsExactly(jpaManager);
                        assertThat(((EntityManagerFactoryInfo) jpaFactory).getDataSource())
                                .isSameAs(historicalDataSource);
                        assertThat(jpaManager.getDataSource()).isSameAs(historicalDataSource);
                        assertThat(jpaManager.getEntityManagerFactory()).isSameAs(jpaFactory);

                        var requestMappings = context.getBean("requestMappingHandlerMapping",
                                        RequestMappingHandlerMapping.class).getHandlerMethods().keySet().stream()
                                .filter(mapping -> mapping.getPatternValues().stream()
                                        .anyMatch(path -> path.startsWith(ApiConstants.OWN_CERTIFICATE_REQUESTS)))
                                .toList();
                        var mvc = MockMvcBuilders.webAppContextSetup(context)
                                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
                        var anonymousMe = mvc.perform(get(ApiConstants.API_V1 + ApiConstants.PRIVATE + "/me"))
                                .andExpect(status().isUnauthorized());
                        if ("mock".equals(profile)) {
                            assertThat(context).hasSingleBean(MockSessionController.class)
                                    .hasBean("mockSecurityFilterChain").doesNotHaveBean("wso2SecurityFilterChain");
                            assertThat(requestMappings).hasSize(2).allSatisfy(mapping ->
                                    assertThat(mapping.getMethodsCondition().getMethods()).containsExactly(RequestMethod.GET));
                            anonymousMe.andExpect(header().doesNotExist("WWW-Authenticate"));
                        } else {
                            assertThat(context).doesNotHaveBean(MockSessionController.class)
                                    .hasBean("wso2SecurityFilterChain").doesNotHaveBean("mockSecurityFilterChain");
                            assertThat(requestMappings).isEmpty();
                            anonymousMe.andExpect(header().string("WWW-Authenticate", "Bearer"));
                        }
                    });
            assertThat(jdbcPools.constructed()).isEmpty();
            verify(historicalDataSource, never()).getConnection();
            verify(historicalDataSource, never()).getConnection(any(), any());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"mock", "wso2"})
    void operationalFlagCannotSwitchTheHistoricalHostPartially(String profile) throws SQLException {
        var dataSource = mock(DataSource.class);
        try (var pools = mockConstruction(HikariPool.class)) {
            contextRunner().withBean(DataSource.class, () -> dataSource)
                    .withPropertyValues("spring.profiles.active=" + profile, "sigi4c.operational.enabled=true")
                    .run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(context.getStartupFailure()).hasMessageContaining(
                                "Operational preparation cannot activate the regular authentication host.");
                    });
            assertThat(pools.constructed()).isEmpty();
            verify(dataSource, never()).getConnection();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "TESIS_ORACLE_USERNAME=TESIS_ESPE",
            "spring.datasource.hikari.username=tesis_espe",
            "spring.datasource.hikari.data-source-properties.user=TESIS_ESPE"
    })
    void shouldRejectSchemaOwnerBeforeOpeningConnections(String ownerSetting) {
        contextRunner()
                .withPropertyValues("spring.profiles.active=mock", ownerSetting)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseMessage("Oracle requires a dedicated non-owner account.");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "spring.profiles.active=",
            "APP_ENV=production",
            "APP_ENV=",
            "spring.profiles.active=mock,wso2",
            "spring.profiles.active=mock,staging",
            "spring.profiles.active=mock,internal-request-sandbox",
            "server.address=0.0.0.0",
            "management.server.port=8090",
            "server.forward-headers-strategy=framework",
            "app.auth.mode=wso2"
    })
    void shouldRejectUnauthorizedAuthConfiguration(String setting) {
        contextRunner()
                .withPropertyValues("spring.profiles.active=mock", setting)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining(" authentication ");
                });
    }

    @Test
    void shouldRequireTheApprovedReadOnlyAccountInMock() {
        contextRunner()
                .withPropertyValues("spring.profiles.active=mock")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseMessage("Mock identity requires the TESIS_APP_RO account.");
                });
    }

    private WebApplicationContextRunner contextRunner() {
        return new WebApplicationContextRunner()
                .withInitializer(context -> {
                    var sources = context.getEnvironment().getPropertySources();
                    sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                    sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                    new ConfigDataApplicationContextInitializer().initialize(context);
                })
                .withUserConfiguration(CertificatesApplication.class)
                .withPropertyValues(
                        "TESIS_ORACLE_JDBC_URL=jdbc:oracle:thin:@//example.invalid:1521/test",
                        "TESIS_ORACLE_USERNAME=test_reader",
                        "TESIS_ORACLE_PASSWORD=test_placeholder",
                        "APP_ENV=local"
                );
    }
}
