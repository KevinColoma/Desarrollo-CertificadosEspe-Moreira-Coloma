/**
 * Archivo: CertificatesApplication.java.
 * Modulo: certificados.
 * Que hace: inicia la aplicacion Spring Boot del modulo de certificados.
 * Descripcion: punto de entrada del host de desarrollo; el negocio vive en el paquete core.
 */
package ec.edu.espe.sigi.certificates;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.sql.init.SqlInitializationAutoConfiguration;


@SpringBootApplication(exclude = SqlInitializationAutoConfiguration.class)
public class CertificatesApplication {

    public static void main(String[] args) {
        SpringApplication.run(CertificatesApplication.class, args);
    }
}
