/**
 * Archivo: Sigi4cDemoHost.java. Modulo: certificados.
 * Host ejecutable solo de pruebas: loopback, Mock real y una base H2 sintetica.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.core.controller.administration.AdministrativeFollowupController;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupService;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcAdministrativeFollowupRepository;
import ec.edu.espe.sigi.certificates.core.controller.administration.ExternalReviewController;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcExternalReviewRepository;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewAccess;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewService;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalCertificatePdfService;
import ec.edu.espe.sigi.certificates.core.controller.administration.AdministrativeCaseController;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseService;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcAdministrativeCaseRepository;
import ec.edu.espe.sigi.certificates.core.controller.reception.ReceptionController;
import ec.edu.espe.sigi.certificates.core.repository.reception.JdbcReceptionRepository;
import ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService;
import ec.edu.espe.sigi.certificates.config.AuthModeGuard;
import ec.edu.espe.sigi.certificates.config.GlobalExceptionHandler;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.config.MockSecurityConfig;
import ec.edu.espe.sigi.certificates.core.controller.identity.MeController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestCommandController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestQueryController;
import ec.edu.espe.sigi.certificates.core.controller.research.ParticipationController;
import ec.edu.espe.sigi.certificates.core.controller.certificates.CertificateTechnicalPdfController;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapperImpl;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificatePdfGenerator;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificatePreviewRenderer;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateTechnicalPdfService;
import ec.edu.espe.sigi.certificates.core.service.certificates.GroupedCertificateService;
import ec.edu.espe.sigi.certificates.core.controller.certificates.GroupedCertificateController;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapperImpl;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.MockSessionController;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.hibernate.dialect.H2Dialect;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.sql.init.SqlInitializationAutoConfiguration;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.support.JdbcTransactionManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.Clock;
import java.time.ZoneId;

public final class Sigi4cDemoHost {

    static final String ENABLE = "--sigi4c.demo.enabled=true";
    static final String PDF_ENABLE = "--synthetic-pdf";
    public static final int PORT = 18086;

    private Sigi4cDemoHost() {}

    public static void main(String[] args) {
        start(args, new StandardEnvironment(), PORT);
    }

    // Puerto efimero solo desde pruebas; la CLI no permite cambiar propiedades o interfaces.
    static ConfigurableApplicationContext start(String[] args, Environment ambient, int port) {
        boolean pdf = List.of(args).equals(List.of(PDF_ENABLE));
        if (!pdf && !List.of(args).equals(List.of(ENABLE))) {
            throw new IllegalStateException("Use only --sigi4c.demo.enabled=true to start the synthetic demo.");
        }
        rejectUnsafeEnvironment(ambient);
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        var values = properties(port);
        if (pdf) {
            values.put("spring.profiles.active", "mock,synthetic-pdf");
            values.put("certificates.technical-pdf.enabled", "true");
        }
        environment.getPropertySources().addFirst(new MapPropertySource("isolated-demo", values));
        var application = new SpringApplication(Configuration.class);
        application.setEnvironment(environment);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        application.setAddCommandLineProperties(false);
        application.setRegisterShutdownHook(true);
        return application.run();
    }

    static void rejectUnsafeEnvironment(Environment environment) {
        Map.of("spring.profiles.active", "mock", "app.auth.mode", "mock",
                "app.environment", "local", "app.env", "local", "server.address", "127.0.0.1",
                "sigi4c.enabled", "false").forEach((key, expected) -> {
            if (environment.containsProperty(key) && !expected.equals(environment.getProperty(key))) {
                throw new IllegalStateException("Incompatible demo setting: " + key);
            }
        });
        for (String key : List.of("spring.profiles.include", "spring.config.location", "spring.config.additional-location",
                "spring.config.import", "spring.config.name", "spring.application.json", "spring.datasource.url",
                "sigi4c.jdbc-url", "management.server.port", "server.forward-headers-strategy")) {
            if (environment.containsProperty(key)) {
                throw new IllegalStateException("External configuration is not accepted by the demo: " + key);
            }
        }
    }

    static Map<String, Object> properties(int port) {
        var values = new LinkedHashMap<String, Object>();
        values.put("sigi4c.demo.enabled", "true");
        values.put("certificates.technical-pdf.enabled", "false");
        values.put("certificates.demo-administration.enabled", "true");
        values.put("spring.config.location", "optional:classpath:/sigi4c-demo-isolated/");
        values.put("spring.profiles.active", "mock");
        values.put("spring.application.name", "sigi4c-synthetic-demo");
        values.put("app.auth.mode", "mock");
        values.put("app.environment", "local");
        values.put("sigi4c.enabled", "false");
        values.put("server.address", "127.0.0.1");
        values.put("server.port", port);
        values.put("server.forward-headers-strategy", "none");
        values.put("server.shutdown", "graceful");
        values.put("spring.lifecycle.timeout-per-shutdown-phase", "10s");
        values.put("server.servlet.session.timeout", "15m");
        values.put("server.servlet.session.tracking-modes", "cookie");
        values.put("server.servlet.session.cookie.name", "SIGI4C_DEMO_SESSION");
        values.put("server.servlet.session.cookie.http-only", "true");
        values.put("server.servlet.session.cookie.same-site", "strict");
        values.put("spring.jackson.time-zone", "America/Guayaquil");
        values.put("spring.jackson.serialization.write-dates-as-timestamps", "false");
        values.put("spring.jpa.open-in-view", "false");
        values.put("spring.jpa.hibernate.ddl-auto", "none");
        values.put("spring.sql.init.mode", "never");
        values.put("spring.flyway.enabled", "false");
        values.put("spring.h2.console.enabled", "false");
        values.put("springdoc.api-docs.enabled", "false");
        values.put("springdoc.swagger-ui.enabled", "false");
        values.put("management.endpoints.enabled-by-default", "false");
        values.put("management.endpoints.web.exposure.exclude", "*");
        values.put("spring.web.resources.add-mappings", "false");
        values.put("app.auth.mock.aliases.docente-carlos", "7101");
        values.put("app.auth.mock.aliases.docente-lucia", "7202");
        values.put("app.auth.mock.aliases.analista-paula", "7303");
        values.put("app.auth.mock.aliases.analista-marco", "7404");
        values.put("app.auth.mock.aliases.director-fernando", "7505");
        values.put("app.auth.mock.aliases.director-demo", "7602");
        values.put("app.auth.mock.aliases.analista-uno", "7603");
        values.put("app.auth.mock.aliases.analista-dos", "7604");
        return values;
    }

    // No hay component scan. Esta configuracion tampoco entra en el escaneo del host habitual.
    // Configuracion lite: sin estereotipo que la haga detectable por component scan.
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class,
            JpaRepositoriesAutoConfiguration.class, SqlInitializationAutoConfiguration.class,
            OAuth2ResourceServerAutoConfiguration.class})
    @Import({AuthModeGuard.class, MockSecurityConfig.class, MockSessionController.class, MeController.class,
             OwnResourceAccess.class, GlobalExceptionHandler.class, InternalRequestQueryController.class,
            ParticipationController.class, ParticipationRowMapper.class, TechnicalPdfConfiguration.class})
    static class Configuration {

        @Bean static BeanFactoryPostProcessor demoGuard(Environment env) {
            return beans -> {
                if (!"true".equals(env.getProperty("sigi4c.demo.enabled"))
                        || !"127.0.0.1".equals(env.getProperty("server.address"))
                        || !"false".equals(env.getProperty("sigi4c.enabled"))) {
                    throw new IllegalStateException("The synthetic demo requires explicit isolated loopback mode.");
                }
            };
        }

        @Bean(destroyMethod = "close") Sigi4cHttpStore store() throws Exception { return new Sigi4cHttpStore(); }
        @Bean PersonIdentityReader identities(Sigi4cHttpStore store) {
            return new Sigi4cIdentityReadAssembly(store.read).reader();
        }
        @Bean MockIdentityService mockIdentities(MockIdentityCatalog catalog, PersonIdentityReader identities) {
            return new MockIdentityService(catalog, identities);
        }
        @Bean Sigi4cDemoAdministrativePolicy administrativePolicy(Environment env, Sigi4cHttpStore store,
                MockIdentityCatalog catalog) throws Exception {
            return new Sigi4cDemoAdministrativePolicy(env, store.read, catalog);
        }
        @Bean InternalRequestMapper mapper() { return new InternalRequestMapperImpl(); }
        @Bean ReceptionService reception(
                Sigi4cHttpStore store, Sigi4cDemoAdministrativePolicy policy, jakarta.validation.Validator validator, Environment env) {
            return new ReceptionService(
                    new JdbcReceptionRepository(store.owner, 7701),
                    () -> policy.require(Sigi4cDemoAdministrativePolicy.Permission.REGISTER_EXTERNAL_CASE),
                    new JdbcTransactionManager(store.owner), Clock.systemUTC(), validator,
                    env.getProperty("certificates.technical-pdf.enabled",Boolean.class,false)
                            ? new JdbcAdministrativeCaseRepository(store.owner) : null);
        }
        @Bean ReceptionController receptionController(ReceptionService reception) {
            return new ReceptionController(reception);
        }
        @Bean AdministrativeCaseService administrativeCases(Sigi4cHttpStore store,
                Sigi4cDemoAdministrativePolicy policy,MockIdentityService identities) {
            return new AdministrativeCaseService(new JdbcAdministrativeCaseRepository(store.owner),
                    new Sigi4cAdministrativeCaseAccess(policy,identities),new JdbcTransactionManager(store.owner),Clock.systemUTC());
        }
        @Bean AdministrativeCaseController administrativeCaseController(AdministrativeCaseService service) {
            return new AdministrativeCaseController(service);
        }
        @Bean(destroyMethod = "close") Sigi4cPortfolioReadAssembly portfolio(Sigi4cHttpStore store,
                OwnResourceAccess access, ParticipationRowMapper mapper) {
            return new Sigi4cPortfolioReadAssembly(store.read, access, mapper, H2Dialect.class, null);
        }
        @Bean ParticipationQueryService portfolioService(Sigi4cPortfolioReadAssembly assembly) {
            return assembly.service();
        }
        @Bean InternalRequestQueryService requests(Sigi4cHttpStore store, OwnResourceAccess access,
                InternalRequestMapper mapper) {
            return new Sigi4cReadAssembly(store.read, access, mapper).service();
        }
        @Bean
        Sigi4cSyntheticCommandRepository commands(Sigi4cHttpStore store) {
            return new Sigi4cSyntheticCommandRepository(store.register);
        }
        @Bean
        InternalRequestCommandService registration(Sigi4cSyntheticCommandRepository repository,
                Sigi4cHttpStore store, OwnResourceAccess access, InternalRequestMapper mapper, Environment env) throws Exception {
            if (env.getProperty("certificates.technical-pdf.enabled", Boolean.class, false)) {
                var issuance = new Sigi4cSyntheticIssuanceService(repository,
                        new Sigi4cSyntheticIssuanceRepository(store.register), access,
                        Clock.system(ZoneId.of("America/Guayaquil")));
                return new InternalRequestCommandService(repository, access, mapper,
                        new JdbcTransactionManager(store.register), issuance);
            }
            return new InternalRequestCommandService(repository, access, mapper, new JdbcTransactionManager(store.register));
        }
        @Bean
        InternalRequestCommandController registrationController(InternalRequestCommandService service,
                ObjectMapper json) {
            return new InternalRequestCommandController(service, json);
        }
    }

    @ConditionalOnProperty(name = "certificates.technical-pdf.enabled", havingValue = "true")
    @Import(CertificateTechnicalPdfController.class)
    static class TechnicalPdfConfiguration {
        @Bean ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService notifications(
                Sigi4cHttpStore store,Sigi4cDemoAdministrativePolicy policy,
                ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService director) {
            new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                    new org.springframework.core.io.ClassPathResource("requests/notifications-demo-fixture.sql")).execute(store.owner);
            return new ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService(
                    new ec.edu.espe.sigi.certificates.core.repository.administration.JdbcCertificateNotificationRepository(store.owner),
                    director,() -> policy.require(Sigi4cDemoAdministrativePolicy.Permission.CONFIRM_EXTERNAL_SIGNATURE),
                    () -> policy.require(Sigi4cDemoAdministrativePolicy.Permission.VIEW_ASSIGNED_EXTERNAL_CASES),
                    new JdbcTransactionManager(store.owner));
        }
        @Bean ec.edu.espe.sigi.certificates.core.controller.administration.CertificateNotificationController notificationController(
                ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService service) {
            return new ec.edu.espe.sigi.certificates.core.controller.administration.CertificateNotificationController(service);
        }
        @Bean ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService directorDemo(
                Sigi4cHttpStore store, Sigi4cDemoAdministrativePolicy policy, JdbcExternalReviewRepository reviews,
                Sigi4cGroupedCertificateRepository grouped) {
            // Dependencia explicita: 8802 existe tras cargar el fixture agrupado aprobado.
            org.springframework.jdbc.datasource.init.DatabasePopulatorUtils.execute(
                    new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                            new org.springframework.core.io.ClassPathResource("requests/director-demo-fixture.sql")),store.owner);
            var signerRenderer = new CertificatePreviewRenderer();
            var signerPdf = new CertificatePdfGenerator(signerRenderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES);
            return new ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService(
                    new ec.edu.espe.sigi.certificates.core.repository.administration.JdbcDirectorDemoRepository(store.owner),
                    new JdbcAdministrativeCaseRepository(store.owner),reviews,
                    () -> policy.require(Sigi4cDemoAdministrativePolicy.Permission.CONFIRM_EXTERNAL_SIGNATURE),
                    () -> policy.require(Sigi4cDemoAdministrativePolicy.Permission.VIEW_DIRECTOR_DASHBOARD),
                    new JdbcTransactionManager(store.owner),Clock.systemUTC(), signerPdf::generateExternalPreview);
        }
        @Bean ec.edu.espe.sigi.certificates.core.controller.administration.DirectorDemoController directorController(
                ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService service) {
            return new ec.edu.espe.sigi.certificates.core.controller.administration.DirectorDemoController(service);
        }
        @Bean Sigi4cGroupedCertificateRepository groupedRepository(Sigi4cHttpStore store) throws Exception {
            return new Sigi4cGroupedCertificateRepository(store.owner);
        }
        @Bean GroupedCertificateService groupedCertificates(Sigi4cGroupedCertificateRepository repository,
                Sigi4cHttpStore store, ParticipationQueryService portfolio, PersonIdentityReader people,
                OwnResourceAccess access) {
            var renderer = new CertificatePreviewRenderer();
            return new GroupedCertificateService(repository, portfolio, people, access,
                    new JdbcTransactionManager(store.owner), Clock.system(ZoneId.of("America/Guayaquil")),
                    renderer, new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES));
        }
        @Bean GroupedCertificateController groupedController(GroupedCertificateService service) {
            return new GroupedCertificateController(service);
        }
        @Bean AdministrativeFollowupService followupService(Sigi4cHttpStore store,Sigi4cDemoAdministrativePolicy policy,
                MockIdentityService identities,JdbcExternalReviewRepository reviews) {
            return new AdministrativeFollowupService(new JdbcAdministrativeCaseRepository(store.owner),reviews,
                    new JdbcAdministrativeFollowupRepository(store.owner),new Sigi4cAdministrativeCaseAccess(policy,identities),
                    new JdbcTransactionManager(store.owner),Clock.systemUTC(),true);
        }
        @Bean AdministrativeFollowupController followupController(AdministrativeFollowupService service) {
            return new AdministrativeFollowupController(service);
        }
        @Bean ExternalReviewAccess externalReviewAccess(Sigi4cDemoAdministrativePolicy policy,MockIdentityService identities) {
            return new Sigi4cAdministrativeCaseAccess(policy,identities);
        }
        @Bean JdbcExternalReviewRepository externalReviews(Sigi4cHttpStore store) {
            return new JdbcExternalReviewRepository(store.owner,true);
        }
        @Bean ExternalReviewService externalReviewService(JdbcExternalReviewRepository repository,
                Sigi4cHttpStore store,ExternalReviewAccess access) {
            return new ExternalReviewService(repository,new JdbcAdministrativeCaseRepository(store.owner),access,
                    new JdbcTransactionManager(store.owner),Clock.systemUTC(),true);
        }
        @Bean ExternalCertificatePdfService externalPdfs(JdbcExternalReviewRepository repository,
                Sigi4cHttpStore store,ExternalReviewAccess access) {
            var generator=new CertificatePdfGenerator(new CertificatePreviewRenderer(),CertificatePdfGenerator.DEFAULT_MAX_BYTES);
            return new ExternalCertificatePdfService(repository,access,new JdbcTransactionManager(store.owner),
                    generator::generateExternal, generator::generateExternalPreview);
        }
        @Bean ExternalReviewController externalReviewController(ExternalReviewService service,ExternalCertificatePdfService pdf) {
            return new ExternalReviewController(service,pdf);
        }
        @Bean CertificateTechnicalPdfService technicalPdfs(InternalRequestQueryService requests,
                ParticipationQueryService portfolio, PersonIdentityReader people, OwnResourceAccess access) {
            return new CertificateTechnicalPdfService(requests, new CertificateDocumentMapperImpl(),
                    new CertificatePdfGenerator(new CertificatePreviewRenderer(), CertificatePdfGenerator.DEFAULT_MAX_BYTES),
                    portfolio, people, access);
        }
    }
}
