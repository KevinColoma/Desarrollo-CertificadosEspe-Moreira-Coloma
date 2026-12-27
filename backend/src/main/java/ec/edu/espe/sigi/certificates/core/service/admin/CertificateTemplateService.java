/**
 * Archivo: CertificateTemplateService.java. Modulo: certificados.
 * Provee la plantilla HTML activa al renderer y permite su edicion controlada desde administracion.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.TemplateDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.administration.TemplateRepository;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class CertificateTemplateService {

    private static final String DEFAULT_TEMPLATE = "certificates/preview/research-demo-v6.html";
    private static final int MAX_CONTENT_CHARS = 150_000;
    private static final List<String> REQUIRED_TOKENS = List.of(
            "{{content}}", "{{footerNotice}}", "{{identifier}}", "{{density}}");
    private static final Pattern FORBIDDEN = Pattern.compile("(?i)<\\s*script|javascript:|(?<![\\w-])on[a-z]+\\s*=");

    private final TemplateRepository repository;
    private final AuditService audit;
    private volatile String templateCache;

    public CertificateTemplateService(TemplateRepository repository, AuditService audit) {
        this.repository = repository;
        this.audit = audit;
    }

    /** Plantilla activa en base de datos; si no existe, usa la version de classpath. */
    public String activeTemplateHtml() {
        String cached = templateCache;
        if (cached != null) {
            return cached;
        }
        String loaded = repository.findActive().map(TemplateDTO.Detail::content)
                .filter(content -> content != null && !content.isBlank())
                .orElseGet(CertificateTemplateService::classpathTemplate);
        templateCache = loaded;
        return loaded;
    }

    public List<TemplateDTO.Summary> list() {
        return repository.findAll();
    }

    public boolean existsTemplateCode(String code) {
        return code != null && repository.findAll().stream().anyMatch(template -> template.code().equalsIgnoreCase(code));
    }

    public TemplateDTO.Detail detail(long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Plantilla no encontrada."));
    }

    public TemplateDTO.Detail update(long id, TemplateDTO.UpdateRequest request, String username, String ip) {
        if (request == null || request.version() == null || request.version().isBlank()
                || request.version().trim().length() > 30) {
            throw new BusinessException("Indica una versión de plantilla de hasta 30 caracteres.");
        }
        String content = request.content() == null ? "" : request.content();
        if (content.isBlank() || content.length() > MAX_CONTENT_CHARS) {
            throw new BusinessException("El contenido HTML es obligatorio y admite hasta " + MAX_CONTENT_CHARS + " caracteres.");
        }
        for (String token : REQUIRED_TOKENS) {
            if (!content.contains(token)) {
                throw new BusinessException("La plantilla debe conservar el marcador " + token + ".");
            }
        }
        if (FORBIDDEN.matcher(content).find()) {
            throw new BusinessException("La plantilla contiene contenido no permitido (scripts o manejadores de eventos).");
        }
        if (repository.updateContent(id, request.version().trim(), content, username) != 1) {
            throw new ResourceNotFoundException("Plantilla no encontrada.");
        }
        // Se invalida el cache; la proxima lectura resuelve la plantilla activa vigente.
        templateCache = null;
        audit.writeEvent(username, null, "PLANTILLA_ACTUALIZADA", "PLANTILLA_CERTIFICADO", Long.toString(id),
                "Versión " + request.version().trim(), ip);
        return detail(id);
    }

    public void refresh() {
        templateCache = null;
    }

    private static String classpathTemplate() {
        try (var stream = new ClassPathResource(DEFAULT_TEMPLATE).getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("No se encontró la plantilla base del certificado.", error);
        }
    }
}
