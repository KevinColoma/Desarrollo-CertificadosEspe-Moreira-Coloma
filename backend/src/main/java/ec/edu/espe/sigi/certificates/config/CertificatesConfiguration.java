/**
 * Archivo: CertificatesConfiguration.java. Modulo: certificados.
 * Ensambla explicitamente servicios del dominio, repositorios JDBC, renderizador y control de acceso.
 */
package ec.edu.espe.sigi.certificates.config;

import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapper;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcAdministrativeCaseRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcAdministrativeFollowupRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcDirectorDemoRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcExternalReviewRepository;
import ec.edu.espe.sigi.certificates.core.repository.certificates.GroupedCertificateRepository;
import ec.edu.espe.sigi.certificates.core.repository.certificates.InternalCertificateIssuanceRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.repository.notifications.NotificationRepository;
import ec.edu.espe.sigi.certificates.core.repository.reception.JdbcReceptionRepository;
import ec.edu.espe.sigi.certificates.core.repository.reception.ReceptionRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseService;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupService;
import ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService;
import ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalCertificatePdfService;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewService;
import ec.edu.espe.sigi.certificates.core.service.administration.SignerService;
import ec.edu.espe.sigi.certificates.core.service.admin.CertificateTemplateService;
import ec.edu.espe.sigi.certificates.core.service.admin.ParameterService;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificatePdfGenerator;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificatePreviewRenderer;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateTechnicalPdfService;
import ec.edu.espe.sigi.certificates.core.service.certificates.GroupedCertificateService;
import ec.edu.espe.sigi.certificates.core.service.certificates.InternalCertificateIssuanceService;
import ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort;
import ec.edu.espe.sigi.certificates.core.service.notifications.NotificationService;
import ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.LocalAccessControl;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import jakarta.validation.Validator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class CertificatesConfiguration {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Guayaquil");
    private static final String CERTIFICATE_PREFIX_KEY = "CERTIFICADO_PREFIJO";

    @Bean
    public Clock clock() {
        return Clock.system(BUSINESS_ZONE);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public LocalAccessControl localAccessControl(JdbcTemplate jdbcTemplate) {
        return new LocalAccessControl(jdbcTemplate);
    }

    @Bean
    public CertificatePreviewRenderer certificatePreviewRenderer(CertificateTemplateService templates) {
        return new CertificatePreviewRenderer(templates::activeTemplateHtml);
    }

    @Bean
    public CertificatePdfGenerator certificatePdfGenerator(CertificatePreviewRenderer renderer,
                                                           SignerService signers) {
        return new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES,
                signers::activeImage,
                (pdf, signedAt, directorSignerId) -> signers.signPdf(pdf, signedAt, directorSignerId));
    }

    @Bean
    public JdbcAdministrativeCaseRepository administrativeCaseRepository(DataSource dataSource) {
        return new JdbcAdministrativeCaseRepository(dataSource);
    }

    @Bean
    public JdbcAdministrativeFollowupRepository administrativeFollowupRepository(DataSource dataSource) {
        return new JdbcAdministrativeFollowupRepository(dataSource);
    }

    @Bean
    public JdbcDirectorDemoRepository directorRepository(DataSource dataSource) {
        return new JdbcDirectorDemoRepository(dataSource);
    }

    @Bean
    public JdbcExternalReviewRepository externalReviewRepository(DataSource dataSource) {
        return new JdbcExternalReviewRepository(dataSource, true);
    }

    @Bean
    public ReceptionRepository receptionRepository(DataSource dataSource) {
        return new JdbcReceptionRepository(dataSource);
    }

    @Bean
    public InternalRequestCommandService internalRequestCommandService(InternalRequestCommandRepository repository,
            OwnResourceAccess access, InternalRequestMapper mapper, PlatformTransactionManager manager,
            InternalCertificateIssuanceRepository certificates, ParameterService parameters, Clock clock,
            NotificationPort notifications) {
        var continuation = new InternalCertificateIssuanceService(repository, certificates, access, clock,
                () -> parameters.value(CERTIFICATE_PREFIX_KEY, "CERT"), notifications);
        return new InternalRequestCommandService(repository, access, mapper, manager, continuation);
    }

    @Bean
    public ReceptionService receptionService(ReceptionRepository repository, LocalAccessControl access,
                                             PlatformTransactionManager manager, Clock clock, Validator validator,
                                             NotificationPort notifications) {
        return new ReceptionService(repository, () -> access.requirePermission(ReceptionService.PERMISSION),
                manager, clock, validator, null, notifications);
    }

    @Bean
    public AdministrativeCaseService administrativeCaseService(JdbcAdministrativeCaseRepository repository,
            LocalAccessControl access, PlatformTransactionManager manager, Clock clock,
            NotificationPort notifications) {
        return new AdministrativeCaseService(repository, access, manager, clock, notifications);
    }

    @Bean
    public AdministrativeFollowupService administrativeFollowupService(JdbcAdministrativeCaseRepository cases,
            JdbcExternalReviewRepository reviews, JdbcAdministrativeFollowupRepository followups,
            LocalAccessControl access, PlatformTransactionManager manager, Clock clock,
            NotificationPort notifications) {
        return new AdministrativeFollowupService(cases, reviews, followups, access, manager, clock, true,
                notifications);
    }

    @Bean
    public ExternalReviewService externalReviewService(JdbcExternalReviewRepository repository,
            JdbcAdministrativeCaseRepository cases, LocalAccessControl access,
            PlatformTransactionManager manager, Clock clock, ParameterService parameters,
            NotificationPort notifications) {
        return new ExternalReviewService(repository, cases, access, manager, clock,
                () -> parameters.booleanValue("FIRMA_REQUERIDA_EXTERNA", true),
                () -> parameters.value(CERTIFICATE_PREFIX_KEY, "CERT"), notifications);
    }

    @Bean
    public ExternalCertificatePdfService externalCertificatePdfService(JdbcExternalReviewRepository repository,
            LocalAccessControl access, PlatformTransactionManager manager, CertificatePdfGenerator generator) {
        return new ExternalCertificatePdfService(repository, access, manager,
                generator::generateExternal, generator::generateExternalPreview);
    }

    @Bean
    public DirectorDemoService directorDemoService(JdbcDirectorDemoRepository repository,
            JdbcAdministrativeCaseRepository cases, JdbcExternalReviewRepository reviews,
            LocalAccessControl access, PlatformTransactionManager manager, Clock clock,
            CertificatePdfGenerator generator, ParameterService parameters, NotificationPort notifications) {
        return new DirectorDemoService(repository, cases, reviews,
                () -> access.requirePermission(DirectorDemoService.SIGN),
                () -> access.requirePermission(DirectorDemoService.DASHBOARD),
                manager, clock, generator::generateExternalPreview,
                (java.util.function.Supplier<String>) () -> parameters.value(CERTIFICATE_PREFIX_KEY, "CERT"),
                notifications);
    }

    @Bean
    public NotificationService notificationService(NotificationRepository repository, Clock clock,
                                                   ParameterService parameters) {
        return new NotificationService(repository, clock,
                () -> parameters.booleanValue("NOTIFICACIONES_HABILITADAS", true));
    }

    @Bean
    public CertificateNotificationService certificateNotificationService(
            NotificationService notifications, ParameterService parameters) {
        return new CertificateNotificationService(notifications,
                () -> parameters.booleanValue("NOTIFICACIONES_HABILITADAS", true));
    }

    @Bean
    public GroupedCertificateService groupedCertificateService(GroupedCertificateRepository repository,
            ParticipationQueryService portfolio, PersonIdentityReader people, SignerService signers,
            OwnResourceAccess access, PlatformTransactionManager manager, Clock clock,
            CertificatePreviewRenderer renderer, CertificatePdfGenerator generator,
            ParameterService parameters, NotificationPort notifications) {
        return new GroupedCertificateService(repository, portfolio, people, signers, access, manager, clock,
                renderer, generator, () -> parameters.intValue("CERTIFICADO_MAX_GRUPAL", 50), notifications);
    }

    @Bean
    public CertificateTechnicalPdfService certificateTechnicalPdfService(InternalRequestQueryService requests,
            CertificateDocumentMapper mapper, CertificatePdfGenerator generator,
            ParticipationQueryService portfolio, PersonIdentityReader people, OwnResourceAccess access) {
        return new CertificateTechnicalPdfService(requests, mapper, generator, portfolio, people, access);
    }
}
