/**
 * Archivo: Wso2SecurityConfig.java.
 * Modulo: certificados.
 * Que hace: configura la seguridad con tokens opacos de WSO2.
 * Descripcion: se activa con el perfil wso2 y reutiliza la introspeccion institucional.
 */
package ec.edu.espe.sigi.certificates.config;

import ec.edu.espe.sigi.certificates.security.CustomOpaqueTokenIntrospector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.security.oauth2.resource.OAuth2ResourceServerProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.security.web.SecurityFilterChain;


@Configuration
@EnableWebSecurity
@Profile("wso2")
public class Wso2SecurityConfig {

    @Bean
    public SecurityFilterChain wso2SecurityFilterChain(HttpSecurity http) throws Exception {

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
                .oauth2ResourceServer(oauth2 -> oauth2.opaqueToken(Customizer.withDefaults()));

        return http.build();
    }

    @Bean
    public OpaqueTokenIntrospector opaqueTokenIntrospector(
            RestTemplateBuilder builder,
            OAuth2ResourceServerProperties properties,
            @Value("${app.validate.clientid:false}") boolean validateClientId,
            @Value("${app.frontend.clientid:}") String frontendClientId,
            @Value("${app.userinfo-url:}") String userInfoUrl,
            @Value("${app.personal-info-url:}") String personalInfoUrl) {
        return new CustomOpaqueTokenIntrospector(
                builder,
                properties,
                validateClientId,
                frontendClientId,
                userInfoUrl,
                personalInfoUrl
        );
    }
}
