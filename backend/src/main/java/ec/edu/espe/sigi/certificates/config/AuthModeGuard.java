/**
 * Archivo: AuthModeGuard.java. Modulo: certificados.
 * Valida que exista un unico perfil de autenticacion coherente con su modo configurado.
 */
package ec.edu.espe.sigi.certificates.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
public class AuthModeGuard {

    private static final String LOCAL_PROFILE = "local";

    private AuthModeGuard() {
    }

    @Bean
    static BeanFactoryPostProcessor verifyAuthMode(Environment environment) {
        return beanFactory -> {
            boolean local = environment.matchesProfiles(LOCAL_PROFILE);
            boolean wso2 = environment.matchesProfiles("wso2");
            String mode = environment.getProperty("app.auth.mode");
            if (local == wso2 || !(local ? LOCAL_PROFILE : "wso2").equals(mode)) {
                throw new IllegalStateException("Activate exactly one matching authentication profile: local or wso2.");
            }
            boolean production = "production".equalsIgnoreCase(environment.getProperty("app.environment"));
            if (local && (production
                    || !LOCAL_PROFILE.equals(environment.getProperty("app.environment"))
                    || !isLoopbackAddress(environment.getProperty("server.address", ""))
                    || !"none".equals(environment.getProperty("server.forward-headers-strategy"))
                    || environment.containsProperty("management.server.port"))) {
                throw new IllegalStateException("Local authentication requires local mode, one loopback listener and no forwarded headers.");
            }
        };
    }

    public static boolean isLoopbackAddress(String address) {
        return "127.0.0.1".equals(address) || "::1".equals(address) || "0:0:0:0:0:0:0:1".equals(address);
    }
}
