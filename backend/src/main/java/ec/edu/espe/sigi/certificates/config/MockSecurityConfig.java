/**
 * Archivo: MockSecurityConfig.java.
 * Modulo: certificados.
 * Que hace: configura seguridad simulada para desarrollo local.
 * Descripcion: activa el filtro mock y deja publicos salud, documentacion y rutas publicas.
 */
package ec.edu.espe.sigi.certificates.config;

import ec.edu.espe.sigi.certificates.security.MockAuthFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;


@Configuration
@EnableWebSecurity
@Profile("mock")
public class MockSecurityConfig {

    @Bean
    public SecurityFilterChain mockSecurityFilterChain(
            HttpSecurity http,
            MockAuthFilter mockAuthFilter
    ) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/actuator/health",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/api/v1.0/public/**"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(mockAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
