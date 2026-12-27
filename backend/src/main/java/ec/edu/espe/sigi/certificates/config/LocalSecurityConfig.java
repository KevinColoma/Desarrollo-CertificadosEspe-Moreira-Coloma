/**
 * Archivo: LocalSecurityConfig.java. Modulo: certificados.
 * Configura sesion por cookie, CSRF y autorizacion por permisos para el perfil local.
 */
package ec.edu.espe.sigi.certificates.config;

import ec.edu.espe.sigi.certificates.core.controller.administration.AdministrativeCaseController;
import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import ec.edu.espe.sigi.certificates.core.service.admin.AuditService;
import ec.edu.espe.sigi.certificates.security.LocalAuthFilter;
import ec.edu.espe.sigi.certificates.security.LocalAuthService;
import ec.edu.espe.sigi.certificates.security.LocalPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

import static ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.*;
import static ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupAccess.*;
import static ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewAccess.*;
import static ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService.DASHBOARD;
import static ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService.SIGN;
import static ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService.PERMISSION;

@Configuration
@EnableWebSecurity
@Profile("local")
public class LocalSecurityConfig {

    private static final String API = "/api/v1.0";
    private static final String PRIVATE = API + "/private";
    private static final String CASES = AdministrativeCaseController.PATH;

    @Bean
    public SecurityFilterChain localSecurityFilterChain(HttpSecurity http, LocalAuthService authService,
                                                       AuditService audit,
                                                       @Value("${server.servlet.session.cookie.name}") String sessionCookieName)
            throws Exception {
        var csrfTokens = new HttpSessionCsrfTokenRepository();
        csrfTokens.setHeaderName(CorsConfig.CSRF_HEADER);
        var sessionMatcher = new AntPathRequestMatcher(API + "/auth/session", HttpMethod.DELETE.name());
        var contextRepository = new ec.edu.espe.sigi.certificates.security.LocalSecurityContextRepository(authService);

        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens))
                .cors(Customizer.withDefaults())
                .requestCache(AbstractHttpConfigurer::disable)
                // La sesion la administran AuthController y LocalSecurityContextRepository; no se
                // permite que Spring Security rote el identificador ni el token CSRF por peticion.
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.none())
                        .sessionAuthenticationStrategy((authentication, request, response) -> { }))
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, denied) -> response.setStatus(HttpStatus.FORBIDDEN.value())))
                .logout(logout -> logout
                        .logoutRequestMatcher(sessionMatcher)
                        .deleteCookies(sessionCookieName)
                        .addLogoutHandler((request, response, authentication) -> {
                            if (authentication != null && authentication.getPrincipal() instanceof LocalPrincipal local) {
                                audit.writeEvent(local.username(), local.personId(), "LOGOUT", "USUARIO", null,
                                        "Cierre de sesión local", request.getRemoteAddr());
                            }
                        })
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, API + "/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.GET, API + "/auth/quick-access").permitAll()
                        .requestMatchers(HttpMethod.POST, API + "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, API + "/auth/password").authenticated()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .hasAuthority(IdentityPermission.ADMIN_PANEL.name())
                        .requestMatchers(HttpMethod.GET, PRIVATE + "/me").authenticated()
                        .requestMatchers(HttpMethod.GET, PRIVATE + "/me/participations", PRIVATE + "/me/participations/*")
                        .hasAuthority(IdentityPermission.VIEW_OWN_PARTICIPATIONS.name())
                        .requestMatchers(HttpMethod.GET, PRIVATE + "/me/certificate-requests",
                                PRIVATE + "/me/certificate-requests/*",
                                PRIVATE + "/me/certificate-requests/*/technical-preview.pdf")
                        .hasAuthority(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name())
                        .requestMatchers(HttpMethod.POST, PRIVATE + "/me/certificate-requests")
                        .hasAuthority(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST.name())
                        .requestMatchers(HttpMethod.POST, PRIVATE + "/me/grouped-certificates/generate",
                                PRIVATE + "/me/grouped-certificates/preview")
                        .hasAuthority(IdentityPermission.GENERATE_OWN_GROUPED_CERTIFICATE.name())
                        .requestMatchers(HttpMethod.GET, PRIVATE + "/me/certificates",
                                PRIVATE + "/me/grouped-certificates/*/pdf")
                        .hasAuthority(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name())
                        .requestMatchers(PRIVATE + "/reception/**").hasAuthority(PERMISSION)
                        .requestMatchers(PRIVATE + "/admin/**").hasAuthority(IdentityPermission.ADMIN_PANEL.name())
                        .requestMatchers(HttpMethod.GET, CASES + "/analysts").hasAuthority(ASSIGN)
                        .requestMatchers(HttpMethod.POST, CASES + "/*/assignment").hasAuthority(ASSIGN)
                        .requestMatchers(HttpMethod.GET, CASES, CASES + "/*")
                        .hasAnyAuthority(VIEW_ALL, VIEW_ASSIGNED)
                        .requestMatchers(HttpMethod.POST, CASES + "/*/start-attention").hasAuthority(START)
                        .requestMatchers(CASES + "/*/requests/*/clarification").hasAuthority(CLARIFY)
                        .requestMatchers(HttpMethod.POST, CASES + "/*/close").hasAuthority(CLOSE)
                        .requestMatchers(CASES + "/*/requests/*/reviews").hasAuthority(REVIEW)
                        .requestMatchers(HttpMethod.GET, CASES + "/*/requests/*/certificate.pdf",
                                CASES + "/*/requests/*/certificate-preview.pdf").hasAuthority(DOWNLOAD)
                        .requestMatchers(HttpMethod.GET, PRIVATE + "/director/dashboard").hasAuthority(DASHBOARD)
                        .requestMatchers(PRIVATE + "/director/**").hasAuthority(SIGN)
                        .requestMatchers(PRIVATE + "/certificate-notifications/**").authenticated()
                        .anyRequest().denyAll())
                .addFilterBefore(new LocalAuthFilter(new org.springframework.security.web.util.matcher.OrRequestMatcher(
                        new AntPathRequestMatcher(PRIVATE + "/**"),
                        new AntPathRequestMatcher(API + "/auth/password"))), CsrfFilter.class);

        return http.build();
    }
}
