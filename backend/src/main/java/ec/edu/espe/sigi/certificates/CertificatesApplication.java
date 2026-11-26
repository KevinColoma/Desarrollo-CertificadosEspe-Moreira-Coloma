/**
 * Archivo: CertificatesApplication.java.
 * Modulo: certificados.
 * Que hace: inicia la aplicacion Spring Boot del modulo de certificados.
 * Descripcion: punto de entrada del host de desarrollo; el negocio vive en el paquete core.
 */
package ec.edu.espe.sigi.certificates;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.sql.init.SqlInitializationAutoConfiguration;


// Fase 1: la unica entidad JPA aun pertenece a la demo; Oracle se verifica por JDBC.
@SpringBootApplication(exclude = {
        HibernateJpaAutoConfiguration.class,
        JpaRepositoriesAutoConfiguration.class,
        SqlInitializationAutoConfiguration.class
})
public class CertificatesApplication {

    public static void main(String[] args) {
        String appEnvironment = System.getenv().getOrDefault("APP_ENV", "local");
        String activeProfiles = System.getProperty(
                "spring.profiles.active",
                System.getenv().getOrDefault("SPRING_PROFILES_ACTIVE", "")
        );
        for (String arg : args) {
            if (arg.startsWith("--spring.profiles.active=")) {
                activeProfiles = arg.substring("--spring.profiles.active=".length());
            }
        }

        if ("production".equalsIgnoreCase(appEnvironment) && !activeProfiles.contains("wso2")) {
            throw new IllegalStateException(
                    "APP_ENV=production requiere el perfil wso2. " +
                            "Ejecute con --spring.profiles.active=wso2."
            );
        }

        SpringApplication.run(CertificatesApplication.class, args);
    }
}
