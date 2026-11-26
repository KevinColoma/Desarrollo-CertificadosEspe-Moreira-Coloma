/**
 * Archivo: CorsConfig.java.
 * Modulo: certificados.
 * Que hace: configura los origenes permitidos para el frontend.
 * Descripcion: los origenes se parametrizan por variable de entorno.
 */
package ec.edu.espe.sigi.certificates.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;


@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:http://localhost:4200}") String allowedOrigins,
            Environment environment) {

        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
                .toList();
        boolean mock = environment.matchesProfiles("mock");
        if (mock && origins.stream().anyMatch(origin ->
                !origin.matches("https?://(?:localhost|127\\.0\\.0\\.1|\\[::1\\])(?::[0-9]{1,5})?"))) {
            throw new IllegalStateException("Mock CORS origins must be local.");
        }

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(mock ? List.of("GET", "POST", "DELETE", "OPTIONS")
                : List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(mock ? List.of("Content-Type", MockSecurityConfig.CSRF_HEADER) : List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
