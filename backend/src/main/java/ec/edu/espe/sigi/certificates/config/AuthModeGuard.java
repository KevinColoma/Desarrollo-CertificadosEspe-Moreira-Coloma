/**
 * Archivo: AuthModeGuard.java.
 * Modulo: certificados.
 * Que hace: impide arrancar con autenticacion simulada en produccion.
 * Descripcion: valida la combinacion APP_ENV=production con el perfil mock.
 */
package ec.edu.espe.sigi.certificates.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

@Component
public class AuthModeGuard {

    public AuthModeGuard(
            Environment environment,
            @Value("${app.environment:local}") String appEnvironment) {

        boolean production = "production".equalsIgnoreCase(appEnvironment);
        boolean mockProfile = environment.acceptsProfiles(Profiles.of("mock"));

        if (production && mockProfile) {
            throw new IllegalStateException(
                    "El perfil mock no puede estar activo cuando APP_ENV=production. " +
                            "Use --spring.profiles.active=wso2."
            );
        }
    }
}
