/**
 * Archivo: OracleIdentityReadOnlyTest.java. Modulo: certificados.
 * Valida los mapeos de identidad contra Oracle solo con la cuenta autorizada.
 * La prueba es optativa y consulta asociaciones existentes sin publicar sus datos.
 */
package ec.edu.espe.sigi.certificates;

import com.zaxxer.hikari.HikariDataSource;
import ec.edu.espe.sigi.certificates.config.IdentityPersistenceConfig;
import ec.edu.espe.sigi.certificates.core.mapper.identity.PersonIdentityMapperImpl;
import ec.edu.espe.sigi.certificates.core.model.identity.PersonRoleId;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRoleRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.RoleRepository;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.dao.DataAccessException;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@Tag("oracle-identity-read-only")
@EnabledIfSystemProperty(named = "tesis.oracle.identity-read-only-test", matches = "true")
class OracleIdentityReadOnlyTest {

    private static final String READ_ONLY_USER = "TESIS_APP_RO";

    @Test
    void shouldReadAnExistingPersonAndItsAssignedRoleThroughJpa() {
        StandardEnvironment environment = new StandardEnvironment();
        ConfigDataEnvironmentPostProcessor.applyTo(environment);
        String url = requiredSetting(environment, "spring.datasource.url");
        String username = requiredSetting(environment, "spring.datasource.username");
        String password = requiredSetting(environment, "spring.datasource.password");
        String service = requiredSetting(environment, "TESIS_ORACLE_EXPECTED_SERVICE");
        String pdb = requiredSetting(environment, "TESIS_ORACLE_EXPECTED_PDB");

        assertTrue(READ_ONLY_USER.equalsIgnoreCase(username), "Esta prueba requiere TESIS_APP_RO.");
        assertTrue(url.startsWith("jdbc:oracle:thin:@//"), "Use una URL Oracle Thin sin credenciales.");
        assertTrue("xepdb1".equalsIgnoreCase(service) && "XEPDB1".equalsIgnoreCase(pdb),
                "Configure el servicio y la PDB de tesis indicados en el README.");

        try (HikariDataSource dataSource = new HikariDataSource()) {
            dataSource.setJdbcUrl(url);
            dataSource.setUsername(READ_ONLY_USER);
            dataSource.setPassword(password);
            dataSource.setReadOnly(true);
            dataSource.setMaximumPoolSize(1);
            dataSource.setMinimumIdle(0);
            dataSource.addDataSourceProperty("oracle.net.CONNECT_TIMEOUT", "5000");
            dataSource.addDataSourceProperty("oracle.jdbc.ReadTimeout", "10000");

            PersonRoleId linkId = readExistingLink(dataSource, service, pdb);

            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withConfiguration(AutoConfigurations.of(HibernateJpaAutoConfiguration.class,
                            TransactionAutoConfiguration.class))
                    .withUserConfiguration(IdentityPersistenceConfig.class, IdentityQueryService.class,
                            PersonIdentityMapperImpl.class)
                    .withBean(DataSource.class, () -> dataSource)
                    .withPropertyValues(
                            "spring.flyway.enabled=false",
                            "spring.sql.init.mode=never",
                            "spring.jpa.hibernate.ddl-auto=none",
                            "spring.jpa.properties.hibernate.hbm2ddl.auto=none",
                            "spring.jpa.properties.jakarta.persistence.schema-generation.database.action=none",
                            "spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false"
                    )
                    .run(context -> {
                        assertTrue(context.getStartupFailure() == null, "No se pudo iniciar el contexto JPA.");
                        var identities = context.getBean(IdentityQueryService.class);
                        var roles = context.getBean(RoleRepository.class);
                        var links = context.getBean(PersonRoleRepository.class);

                        var identity = identities.findById(linkId.getPersonId())
                                .orElseThrow(() -> new AssertionError("JPA no encontro la persona de la relacion."));
                        var role = roles.findById(linkId.getRoleId())
                                .orElseThrow(() -> new AssertionError("JPA no encontro el rol del catalogo."));
                        assertTrue(links.findById(linkId).isPresent(), "JPA no encontro la clave compuesta.");
                        assertTrue(identity.roles().contains(role.getName()), "El DTO no contiene el rol asociado.");
                    });
        } catch (SQLException exception) {
            fail("Fallo la comprobacion de Oracle: SQLState " + exception.getSQLState()
                    + ", codigo Oracle " + exception.getErrorCode());
        } catch (DataAccessException exception) {
            fail("Fallo la consulta JPA de identidad: " + exception.getClass().getSimpleName());
        }
    }

    private static String requiredSetting(StandardEnvironment environment, String key) {
        String value = environment.getRequiredProperty(key);
        assertFalse(value.isBlank(), () -> "Configure " + key + " antes de ejecutar esta prueba.");
        return value;
    }

    private static PersonRoleId readExistingLink(DataSource dataSource, String service, String pdb)
            throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement()) {
            try (var session = statement.executeQuery("""
                    SELECT SYS_CONTEXT('USERENV', 'SESSION_USER'),
                           SYS_CONTEXT('USERENV', 'SERVICE_NAME'),
                           SYS_CONTEXT('USERENV', 'CON_NAME')
                    FROM DUAL
                    """)) {
                assertTrue(session.next() && READ_ONLY_USER.equalsIgnoreCase(session.getString(1))
                                && service.equalsIgnoreCase(session.getString(2))
                                && pdb.equalsIgnoreCase(session.getString(3)),
                        "La sesion efectiva no coincide con la cuenta, el servicio y la PDB autorizados.");
            }
            try (var links = statement.executeQuery("""
                    SELECT ID_PERSONA, ID_ROL
                    FROM TESIS_ESPE.PERSONA_ROL
                    FETCH FIRST 1 ROWS ONLY
                    """)) {
                assertTrue(links.next(), "Se requiere una relacion persona-rol existente para verificar el mapeo.");
                return new PersonRoleId(links.getLong(1), links.getLong(2));
            }
        }
    }
}
