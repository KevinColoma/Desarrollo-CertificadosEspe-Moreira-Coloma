/**
 * Archivo: MockSecurityConfig.java.
 * Modulo: certificados.
 * Configura sesiones, CSRF y autorizacion local con denegacion por defecto.
 */
package ec.edu.espe.sigi.certificates.config;

import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.security.MockAuthFilter;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.MockSessionController;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.MvcRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.web.servlet.handler.HandlerMappingIntrospector;


@Configuration
@EnableWebSecurity
@Profile("mock")
@EnableConfigurationProperties(MockIdentityCatalog.class)
public class MockSecurityConfig {

    public static final String CSRF_HEADER = "X-XSRF-TOKEN";

    @Bean
    public SecurityFilterChain mockSecurityFilterChain(
            HttpSecurity http,
            MockIdentityService identities,
            ObjectProvider<InternalRequestCommandService> commands,
            HandlerMappingIntrospector introspector,
            @Value("${server.servlet.session.cookie.name}") String sessionCookieName
    ) throws Exception {
        var routes = new MvcRequestMatcher.Builder(introspector);
        var portfolio = new OrRequestMatcher(routes.pattern(HttpMethod.GET, ApiConstants.OWN_PARTICIPATIONS),
                routes.pattern(HttpMethod.GET, ApiConstants.OWN_PARTICIPATIONS + ApiConstants.PARTICIPATION_DETAIL));
        var internalRequests = new OrRequestMatcher(routes.pattern(HttpMethod.GET, ApiConstants.OWN_CERTIFICATE_REQUESTS),
                routes.pattern(HttpMethod.GET, ApiConstants.OWN_CERTIFICATE_REQUESTS + ApiConstants.CERTIFICATE_REQUEST_DETAIL));
        // El servicio de escritura solo se ensambla desde la configuracion sintetica de pruebas.
        boolean registrationAvailable = commands.getIfAvailable() != null;
        var registration = routes.pattern(HttpMethod.POST, ApiConstants.OWN_CERTIFICATE_REQUESTS);
        HttpSessionCsrfTokenRepository csrfTokens = new HttpSessionCsrfTokenRepository();
        csrfTokens.setHeaderName(CSRF_HEADER);

        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens))
                .cors(Customizer.withDefaults())
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .securityContext(context -> context.securityContextRepository(new NullSecurityContextRepository()))
                .exceptionHandling(errors -> {
                    errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        // sendError dispararia otro despacho a /error y podria sustituir el 403 por 401.
                        .defaultAccessDeniedHandlerFor(
                                (request, response, denied) -> response.setStatus(HttpStatus.FORBIDDEN.value()),
                                new OrRequestMatcher(portfolio, internalRequests));
                    if (registrationAvailable) {
                        errors.defaultAccessDeniedHandlerFor((request, response, denied) -> {
                            var authentication = SecurityContextHolder.getContext().getAuthentication();
                            // El filtro CSRF actua antes del control de autoridades.
                            response.setStatus(authentication != null && authentication.getPrincipal() instanceof MockPrincipal
                                    ? HttpStatus.FORBIDDEN.value() : HttpStatus.UNAUTHORIZED.value());
                        }, registration);
                    }
                    errors.defaultAccessDeniedHandlerFor(new AccessDeniedHandlerImpl(), AnyRequestMatcher.INSTANCE);
                })
                .logout(logout -> logout
                        .logoutRequestMatcher(routes.pattern(HttpMethod.DELETE, MockSessionController.SESSION_PATH))
                        .deleteCookies(sessionCookieName)
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.GET, MockSessionController.CSRF_PATH).permitAll()
                        .requestMatchers(HttpMethod.POST, MockSessionController.SESSION_PATH).permitAll()
                        .requestMatchers(HttpMethod.GET, ApiConstants.API_V1 + ApiConstants.PRIVATE + "/me")
                        .hasAuthority(IdentityPermission.VIEW_OWN_CONTEXT.name())
                        .requestMatchers(portfolio)
                        .hasAuthority(IdentityPermission.VIEW_OWN_PARTICIPATIONS.name())
                        .requestMatchers(internalRequests)
                        .hasAuthority(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name());
                    if (registrationAvailable) {
                        auth.requestMatchers(registration).hasAuthority(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST.name());
                    }
                    auth.anyRequest().denyAll();
                })
                .addFilterBefore(new MockAuthFilter(identities,
                        routes.pattern(ApiConstants.API_V1 + ApiConstants.PRIVATE + "/**"), registrationAvailable),
                        CsrfFilter.class);

        return http.build();
    }
}
