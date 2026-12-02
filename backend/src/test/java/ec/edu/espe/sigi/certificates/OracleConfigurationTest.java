/**
 * Archivo: OracleConfigurationTest.java. Modulo: certificados.
 * Verifica sin red la configuracion efectiva y la ausencia de inicializadores
 * de base de datos en los perfiles del host.
 */
package ec.edu.espe.sigi.certificates;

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
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateService;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.security.MockSessionController;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.util.ClassUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
                    assertThat(context).doesNotHaveBean("flyway")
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
