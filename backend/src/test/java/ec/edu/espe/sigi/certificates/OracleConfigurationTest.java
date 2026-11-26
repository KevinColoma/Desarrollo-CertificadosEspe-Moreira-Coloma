/**
 * Archivo: OracleConfigurationTest.java. Modulo: certificados.
 * Verifica sin red la configuracion efectiva y la ausencia de inicializadores
 * de base de datos en los perfiles del host.
 */
package ec.edu.espe.sigi.certificates;

import ec.edu.espe.sigi.certificates.core.controller.certificates.CertificateController;
import ec.edu.espe.sigi.certificates.core.repository.certificates.CertificateRepository;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateService;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.util.ClassUtils;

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
        new WebApplicationContextRunner()
                .withInitializer(context -> {
                    var sources = context.getEnvironment().getPropertySources();
                    sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                    sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                    new ConfigDataApplicationContextInitializer().initialize(context);
                })
                .withUserConfiguration(CertificatesApplication.class)
                .withBean(DataSource.class, () -> dataSource)
                .withPropertyValues(
                        "spring.profiles.active=" + profile,
                        "TESIS_ORACLE_JDBC_URL=jdbc:oracle:thin:@//example.invalid:1521/test",
                        "TESIS_ORACLE_USERNAME=test_reader",
                        "TESIS_ORACLE_PASSWORD=test_placeholder"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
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
                            .doesNotHaveBean(EntityManagerFactory.class)
                            .doesNotHaveBean(CertificateRepository.class)
                            .doesNotHaveBean(CertificateService.class)
                            .doesNotHaveBean(CertificateController.class);
                    verify(dataSource, never()).getConnection();
                    verify(dataSource, never()).getConnection(any(), any());
                });
    }
}
