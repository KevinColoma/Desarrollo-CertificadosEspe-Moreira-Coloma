/**
 * Archivo: AuthModeGuard.java.
 * Modulo: certificados.
 * Valida los perfiles y la configuracion efectiva antes de abrir el servidor.
 */
package ec.edu.espe.sigi.certificates.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.List;

@Configuration(proxyBeanMethods = false)
public class AuthModeGuard {

    @Bean
    static BeanFactoryPostProcessor verifyAuthMode(Environment environment) {
        return beanFactory -> {
            // Esta bandera pertenece a una preparacion no-web explicita, nunca al host historico.
            if (environment.getProperty("sigi4c.operational.enabled", Boolean.class, false)) {
                throw new IllegalStateException("Operational preparation cannot activate the regular authentication host.");
            }
            boolean mock = environment.matchesProfiles("mock");
            boolean wso2 = environment.matchesProfiles("wso2");
            boolean syntheticPdf = List.of(environment.getActiveProfiles()).equals(List.of("mock", "synthetic-pdf"))
                    && environment.getProperty("sigi4c.demo.enabled", Boolean.class, false)
                    && environment.getProperty("certificates.technical-pdf.enabled", Boolean.class, false)
                    && "false".equals(environment.getProperty("sigi4c.enabled"));
            String mode = environment.getProperty("app.auth.mode");
            if (mock == wso2 || !(mock ? "mock" : "wso2").equals(mode)) {
                throw new IllegalStateException("Activate exactly one matching authentication profile: mock or wso2.");
            }
            if (mock && !((List.of(environment.getActiveProfiles()).equals(List.of("mock")) || syntheticPdf)
                    && "local".equals(environment.getProperty("app.environment"))
                    && isLoopbackAddress(environment.getProperty("server.address", ""))
                    && "none".equals(environment.getProperty("server.forward-headers-strategy"))
                    && !environment.containsProperty("management.server.port"))) {
                throw new IllegalStateException("Mock authentication requires explicit local mode, one loopback listener and no forwarded headers.");
            }
        };
    }

    public static boolean isLoopbackAddress(String address) {
        return "127.0.0.1".equals(address) || "::1".equals(address) || "0:0:0:0:0:0:0:1".equals(address);
    }
}
