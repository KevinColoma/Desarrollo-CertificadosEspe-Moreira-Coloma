/**
 * Archivo: AdminOverviewService.java. Modulo: certificados.
 * Ensambla el resumen administrativo: KPIs del modulo y datos vigentes de sistema, plantilla y firmante.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.OverviewDTO;
import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.dto.admin.TemplateDTO;
import ec.edu.espe.sigi.certificates.core.repository.admin.AdminOverviewRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcDirectorDemoRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.TemplateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AdminOverviewService {

    private final AdminOverviewRepository repository;
    private final SignerRepository signers;
    private final TemplateRepository templates;
    private final JdbcDirectorDemoRepository directorRepository;
    private final String timeZone;
    private final String sessionTimeout;

    public AdminOverviewService(AdminOverviewRepository repository, SignerRepository signers,
                                TemplateRepository templates, JdbcDirectorDemoRepository directorRepository,
                                @Value("${spring.jackson.time-zone:America/Guayaquil}") String timeZone,
                                @Value("${server.servlet.session.timeout:15m}") String sessionTimeout) {
        this.repository = repository;
        this.signers = signers;
        this.templates = templates;
        this.directorRepository = directorRepository;
        this.timeZone = timeZone;
        this.sessionTimeout = sessionTimeout;
    }

    public OverviewDTO overview() {
        var template = templates.findActive();
        var signer = signers.findActive();
        var system = new OverviewDTO.SystemInfo(
                "CERTIFICADOS",
                repository.databaseProduct(),
                repository.serverTime(),
                timeZone,
                "dd/MM/yyyy (es-EC)",
                sessionTimeout,
                template.map(TemplateDTO.Detail::code).orElse("(plantilla de classpath)"),
                template.map(TemplateDTO.Detail::version).orElse("v6"),
                signer.map(SignerDTO.Active::name).orElse("Sin firmante activo"),
                signer.map(SignerDTO.Active::position).orElse("—"),
                signer.map(SignerDTO.Active::startDate).orElse(null));
        var counters = repository.counters(directorRepository.pendingCount());
        return new OverviewDTO(system, counters);
    }
}
