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
            boolean mock = environment.matchesProfiles("mock");
            boolean wso2 = environment.matchesProfiles("wso2");
            String mode = environment.getProperty("app.auth.mode");
            if (mock == wso2 || !(mock ? "mock" : "wso2").equals(mode)) {
                throw new IllegalStateException("Activate exactly one matching authentication profile: mock or wso2.");
            }
            if (mock && !(List.of(environment.getActiveProfiles()).equals(List.of("mock"))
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
