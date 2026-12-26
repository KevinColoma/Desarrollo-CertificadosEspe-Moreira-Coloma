/**
 * Archivo: MockSecurityConfig.java.
 * Modulo: certificados.
 * Configura sesiones, CSRF y autorizacion local con denegacion por defecto.
 */
package ec.edu.espe.sigi.certificates.config;

import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import ec.edu.espe.sigi.certificates.core.controller.administration.AdministrativeFollowupController;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupService;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupAccess;
import ec.edu.espe.sigi.certificates.core.controller.administration.ExternalReviewController;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewService;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewAccess;
import ec.edu.espe.sigi.certificates.core.controller.administration.AdministrativeCaseController;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseService;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess;
import ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService;
import ec.edu.espe.sigi.certificates.core.controller.reception.ReceptionController;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateTechnicalPdfService;
import ec.edu.espe.sigi.certificates.core.controller.certificates.CertificateTechnicalPdfController;
import ec.edu.espe.sigi.certificates.core.controller.certificates.GroupedCertificateController;
import ec.edu.espe.sigi.certificates.core.service.certificates.GroupedCertificateService;
import ec.edu.espe.sigi.certificates.security.MockAuthFilter;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.MockPermissionExtension;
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
            ObjectProvider<CertificateTechnicalPdfService> technicalPdfs,
            ObjectProvider<GroupedCertificateService> groupedCertificates,
            ObjectProvider<MockPermissionExtension> permissionExtensions,
            ObjectProvider<ReceptionService> receptions,
            ObjectProvider<AdministrativeCaseService> administrativeCases,
            ObjectProvider<ExternalReviewService> externalReviews,
            ObjectProvider<AdministrativeFollowupService> followups,
            ObjectProvider<ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService> directorDemo,
            ObjectProvider<ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService> notifications,
            HandlerMappingIntrospector introspector,
            @Value("${server.servlet.session.cookie.name}") String sessionCookieName
    ) throws Exception {
        var routes = new MvcRequestMatcher.Builder(introspector);
        var portfolio = new OrRequestMatcher(routes.pattern(HttpMethod.GET, ApiConstants.OWN_PARTICIPATIONS),
                routes.pattern(HttpMethod.GET, ApiConstants.OWN_PARTICIPATIONS + ApiConstants.PARTICIPATION_DETAIL));
        var requestList = routes.pattern(HttpMethod.GET, ApiConstants.OWN_CERTIFICATE_REQUESTS);
        var requestDetail = routes.pattern(HttpMethod.GET, ApiConstants.OWN_CERTIFICATE_REQUESTS + ApiConstants.CERTIFICATE_REQUEST_DETAIL);
        var internalRequests = technicalPdfs.getIfAvailable() == null
                ? new OrRequestMatcher(requestList, requestDetail)
                : new OrRequestMatcher(requestList, requestDetail,
                        routes.pattern(HttpMethod.GET, ApiConstants.OWN_CERTIFICATE_REQUESTS + CertificateTechnicalPdfController.SUFFIX));
        // El servicio de escritura solo se ensambla desde la configuracion sintetica de pruebas.
        boolean registrationAvailable = commands.getIfAvailable() != null;
        var registration = routes.pattern(HttpMethod.POST, ApiConstants.OWN_CERTIFICATE_REQUESTS);
        boolean groupedAvailable = groupedCertificates.getIfAvailable() != null;
        var groupedGeneration = new OrRequestMatcher(
                routes.pattern(HttpMethod.POST, GroupedCertificateController.PATH + "/generate"),
                routes.pattern(HttpMethod.POST, GroupedCertificateController.PATH + "/preview"));
        boolean receptionAvailable = receptions.getIfAvailable() != null;
        var receptionRoutes = new OrRequestMatcher(
                routes.pattern(HttpMethod.GET, ReceptionController.PATH + "/applicant"),
                routes.pattern(HttpMethod.POST, ReceptionController.PATH + "/cases"),
                routes.pattern(HttpMethod.GET, ReceptionController.PATH + "/cases/{caseId}"));
        HttpSessionCsrfTokenRepository csrfTokens = new HttpSessionCsrfTokenRepository();
        boolean administrationAvailable=administrativeCases.getIfAvailable()!=null;
        var caseRead=new OrRequestMatcher(routes.pattern(HttpMethod.GET,AdministrativeCaseController.PATH),
                routes.pattern(HttpMethod.GET,AdministrativeCaseController.PATH+"/{caseId}"));
        var analysts=routes.pattern(HttpMethod.GET,AdministrativeCaseController.PATH+"/analysts");
        var assignment=routes.pattern(HttpMethod.POST,AdministrativeCaseController.PATH+"/{caseId}/assignment");
        var startAttention=routes.pattern(HttpMethod.POST,AdministrativeCaseController.PATH+"/{caseId}/start-attention");
        boolean reviewsAvailable=externalReviews.getIfAvailable()!=null;
        var reviewRoutes=new OrRequestMatcher(routes.pattern(HttpMethod.GET,ExternalReviewController.PATH+"/reviews"),
                routes.pattern(HttpMethod.POST,ExternalReviewController.PATH+"/reviews"));
        var externalPdf=new OrRequestMatcher(routes.pattern(HttpMethod.GET,ExternalReviewController.PATH+"/certificate.pdf"),
                routes.pattern(HttpMethod.GET,ExternalReviewController.PATH+"/certificate-preview.pdf"));
        boolean followupsAvailable=followups.getIfAvailable()!=null;
        var clarificationRoutes=new OrRequestMatcher(
                routes.pattern(HttpMethod.GET,AdministrativeCaseController.PATH+AdministrativeFollowupController.CLARIFICATION),
                routes.pattern(HttpMethod.POST,AdministrativeCaseController.PATH+AdministrativeFollowupController.CLARIFICATION));
        var closeCase=routes.pattern(HttpMethod.POST,AdministrativeCaseController.PATH+AdministrativeFollowupController.CLOSE);
        boolean directorAvailable=directorDemo.getIfAvailable()!=null;
        String directorPath=ec.edu.espe.sigi.certificates.core.controller.administration.DirectorDemoController.PATH;
        var dashboard=routes.pattern(HttpMethod.GET,directorPath+"/dashboard");
        var signatures=new OrRequestMatcher(routes.pattern(HttpMethod.GET,directorPath+"/pending-signatures"),
                routes.pattern(HttpMethod.GET,directorPath+"/pending-signatures/{caseId}/requests/{requestId}"),
                routes.pattern(HttpMethod.GET,directorPath+"/pending-signatures/{caseId}/requests/{requestId}/preview.pdf"),
                routes.pattern(HttpMethod.POST,directorPath+"/cases/{caseId}/requests/{requestId}/signature"));
        boolean notificationsAvailable=notifications.getIfAvailable()!=null;
        String notificationPath=ec.edu.espe.sigi.certificates.core.controller.administration.CertificateNotificationController.PATH;
        var notificationRead=routes.pattern(HttpMethod.GET,notificationPath);
        var notificationMark=routes.pattern(HttpMethod.POST,notificationPath+"/{requestId}/read");
        csrfTokens.setHeaderName(CSRF_HEADER);

        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens))
                .cors(Customizer.withDefaults())
                .requestCache(AbstractHttpConfigurer::disable)
                // Conserva IF_REQUIRED (valor por defecto), sin activar la deteccion legacy
                // al fijarlo explicitamente. MockSessionController renueva sesion/CSRF al login;
                // con repositorio nulo no se debe repetir esa estrategia al restaurar identidad.
                .sessionManagement(session -> session.requireExplicitAuthenticationStrategy(true))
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
                    if (groupedAvailable) {
                        errors.defaultAccessDeniedHandlerFor((request, response, denied) ->
                                response.setStatus(SecurityContextHolder.getContext().getAuthentication() != null
                                        && SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof MockPrincipal
                                        ? HttpStatus.FORBIDDEN.value() : HttpStatus.UNAUTHORIZED.value()), groupedGeneration);
                    }
                    if (receptionAvailable) {
                        errors.defaultAccessDeniedHandlerFor(
                                (request, response, denied) -> response.setStatus(HttpStatus.FORBIDDEN.value()),
                                receptionRoutes);
                    }
                    if(administrationAvailable) {
                        errors.defaultAccessDeniedHandlerFor(
                                (request,response,denied) -> response.setStatus(HttpStatus.FORBIDDEN.value()),
                                new OrRequestMatcher(caseRead,analysts,assignment,startAttention));
                    }
                    if(reviewsAvailable) {
                        errors.defaultAccessDeniedHandlerFor(
                                (request,response,denied) -> response.setStatus(HttpStatus.FORBIDDEN.value()),
                                new OrRequestMatcher(reviewRoutes,externalPdf));
                    }
                    if(followupsAvailable) {
                        errors.defaultAccessDeniedHandlerFor((request,response,denied) -> response.setStatus(HttpStatus.FORBIDDEN.value()),
                                new OrRequestMatcher(clarificationRoutes,closeCase));
                    }
                    if(directorAvailable) {
                        errors.defaultAccessDeniedHandlerFor((request,response,denied) -> response.setStatus(HttpStatus.FORBIDDEN.value()),
                                new OrRequestMatcher(dashboard,signatures));
                    }
                    if(notificationsAvailable) {
                        errors.defaultAccessDeniedHandlerFor((request,response,denied) -> response.setStatus(HttpStatus.FORBIDDEN.value()),
                                new OrRequestMatcher(notificationRead,notificationMark));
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
                    if (groupedAvailable) {
                        auth.requestMatchers(groupedGeneration).hasAuthority(IdentityPermission.GENERATE_OWN_GROUPED_CERTIFICATE.name());
                    }
                    if (receptionAvailable) {
                        auth.requestMatchers(receptionRoutes).hasAuthority(ReceptionService.PERMISSION);
                    }
                    if(administrationAvailable) {
                        // La ruta literal debe preceder al detalle variable.
                        auth.requestMatchers(analysts).hasAuthority(AdministrativeCaseAccess.ASSIGN);
                        auth.requestMatchers(caseRead).hasAnyAuthority(AdministrativeCaseAccess.VIEW_ALL,AdministrativeCaseAccess.VIEW_ASSIGNED);
                        auth.requestMatchers(assignment).hasAuthority(AdministrativeCaseAccess.ASSIGN);
                        auth.requestMatchers(startAttention).hasAuthority(AdministrativeCaseAccess.START);
                    }
                    if(reviewsAvailable) {
                        auth.requestMatchers(reviewRoutes).hasAuthority(ExternalReviewAccess.REVIEW);
                        auth.requestMatchers(externalPdf).hasAuthority(ExternalReviewAccess.DOWNLOAD);
                    }
                    if(followupsAvailable) {
                        auth.requestMatchers(clarificationRoutes).hasAuthority(AdministrativeFollowupAccess.CLARIFY);
                        auth.requestMatchers(closeCase).hasAuthority(AdministrativeFollowupAccess.CLOSE);
                    }
                    if(directorAvailable) {
                        auth.requestMatchers(dashboard).hasAuthority(ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService.DASHBOARD);
                        auth.requestMatchers(signatures).hasAuthority(ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService.SIGN);
                    }
                    if(notificationsAvailable) {
                        auth.requestMatchers(notificationRead).hasAnyAuthority(
                                ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService.SIGN,
                                AdministrativeCaseAccess.VIEW_ASSIGNED);
                        auth.requestMatchers(notificationMark).hasAuthority(AdministrativeCaseAccess.VIEW_ASSIGNED);
                    }
                    auth.anyRequest().denyAll();
                })
                .addFilterBefore(new MockAuthFilter(identities,
                        routes.pattern(ApiConstants.API_V1 + ApiConstants.PRIVATE + "/**"), registrationAvailable,
                        permissionExtensions.getIfAvailable(() -> MockPermissionExtension.NONE)),
                        CsrfFilter.class);

        return http.build();
    }
}
