/**
 * Archivo: InternalRequestSandbox.java. Modulo: certificados.
 * Arranca el host local con datos sinteticos y una conexion H2 fija en memoria.
 */
package ec.edu.espe.sigi.requestsandbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.CertificatesApplication;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestCommandController;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.support.JdbcTransactionManager;

import java.time.ZoneId;
import java.util.UUID;

public final class InternalRequestSandbox {

    private InternalRequestSandbox() {
    }

    public static void main(String[] args) {
        new SpringApplication(CertificatesApplication.class, Configuration.class).run(
                "--spring.profiles.active=mock",
                "--app.environment=local",
                "--server.address=127.0.0.1",
                "--server.port=18084",
                "--server.forward-headers-strategy=none",
                "--server.servlet.session.cookie.name=SIGI_SANDBOX_SESSION",
                "--app.cors.allowed-origins=http://127.0.0.1:14204",
                "--spring.jpa.hibernate.ddl-auto=none",
                "--spring.sql.init.mode=never",
                "--app.auth.mock.aliases.docente-carlos=101",
                "--app.auth.mock.aliases.docente-lucia=202",
                "--app.auth.mock.aliases.analista-paula=303");
    }

    // El paquete hermano de certificates esta fuera del escaneo de la aplicacion.
    @TestConfiguration(proxyBeanMethods = false)
    public static class Configuration {

        @Bean(destroyMethod = "shutdown")
        EmbeddedDatabase dataSource() {
            return new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2)
                    .setName("request-sandbox-" + UUID.randomUUID() + ";MODE=Oracle")
                    .addScript("classpath:requests/internal-request-sandbox.sql")
                    .build();
        }

        @Bean
        InternalRequestCommandRepository internalRequestCommandRepository(EmbeddedDatabase database,
                                                                         @Value("${spring.jackson.time-zone}") String zone) {
            return new H2InternalRequestCommandRepository(new JdbcTemplate(database), ZoneId.of(zone));
        }

        @Bean
        InternalRequestCommandService internalRequestCommandService(InternalRequestCommandRepository repository,
                OwnResourceAccess access, InternalRequestMapper mapper, EmbeddedDatabase database) {
            // Solo el gestor JPA regular se registra como bean; este gestor queda ligado al comando y a H2.
            return new InternalRequestCommandService(repository, access, mapper, new JdbcTransactionManager(database));
        }

        @Bean
        InternalRequestCommandController internalRequestCommandController(InternalRequestCommandService service,
                                                                          ObjectMapper json) {
            return new InternalRequestCommandController(service, json);
        }
    }
}
