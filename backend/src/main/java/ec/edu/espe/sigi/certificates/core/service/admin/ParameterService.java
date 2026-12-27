/**
 * Archivo: ParameterService.java. Modulo: certificados.
 * Lee y valida los parametros de flujo del sistema (PARAMETRO_SISTEMA).
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.ParameterDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.admin.ParameterRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class ParameterService {

    private static final String ACTIVE_TEMPLATE_KEY = "PLANTILLA_ACTIVA";

    private final ParameterRepository repository;
    private final AuditService audit;
    private final CertificateTemplateService templates;

    public ParameterService(ParameterRepository repository, AuditService audit,
                            CertificateTemplateService templates) {
        this.repository = repository;
        this.audit = audit;
        this.templates = templates;
    }

    public String value(String key, String fallback) {
        return repository.find(key).map(ParameterDTO::value)
                .filter(value -> value != null && !value.isBlank()).orElse(fallback);
    }

    public int intValue(String key, int fallback) {
        try {
            return Integer.parseInt(value(key, Integer.toString(fallback)).trim());
        } catch (NumberFormatException invalid) {
            return fallback;
        }
    }

    public boolean booleanValue(String key, boolean fallback) {
        String value = value(key, Boolean.toString(fallback));
        return "true".equalsIgnoreCase(value.trim());
    }

    public List<ParameterDTO> list() {
        return repository.findAll();
    }

    public ParameterDTO update(String key, String value, String username, String ip) {
        var current = repository.find(key)
                .orElseThrow(() -> new ResourceNotFoundException("Parámetro no encontrado."));
        if (value == null || value.isBlank() || value.length() > 500) {
            throw new BusinessException("El valor del parámetro es obligatorio y admite hasta 500 caracteres.");
        }
        String normalized = value.trim();
        switch (current.type()) {
            case "NUMERO" -> {
                try {
                    int number = Integer.parseInt(normalized);
                    if (number < 0) {
                        throw new BusinessException("El parámetro requiere un número mayor o igual a cero.");
                    }
                } catch (NumberFormatException invalid) {
                    throw new BusinessException("El parámetro requiere un valor numérico entero.");
                }
            }
            case "BOOLEANO" -> {
                if (!"true".equalsIgnoreCase(normalized) && !"false".equalsIgnoreCase(normalized)) {
                    throw new BusinessException("El parámetro booleano solo admite true o false.");
                }
                normalized = normalized.toLowerCase(Locale.ROOT);
            }
            default -> {
                // Texto libre validado por longitud.
            }
        }
        normalized = validateDomain(key, normalized);
        if (repository.update(key, normalized, username) != 1) {
            throw new ResourceNotFoundException("Parámetro no encontrado.");
        }
        if (ACTIVE_TEMPLATE_KEY.equals(key)) {
            templates.refresh();
        }
        audit.writeEvent(username, null, "PARAMETRO_ACTUALIZADO", "PARAMETRO_SISTEMA", key,
                "Valor actualizado de " + current.value() + " a " + normalized, ip);
        return repository.find(key).orElseThrow();
    }

    private String validateDomain(String key, String value) {
        return switch (key) {
            case "CERTIFICADO_PREFIJO" -> {
                String prefix = value.toUpperCase(Locale.ROOT);
                if (!prefix.matches("[A-Z0-9][A-Z0-9_-]{0,19}")) {
                    throw new BusinessException("El prefijo del certificado admite hasta 20 letras, números, guion o guion bajo.");
                }
                yield prefix;
            }
            case "CERTIFICADO_MAX_GRUPAL" -> {
                int max = parseNumber(value);
                if (max < 1 || max > 100) {
                    throw new BusinessException("El máximo de participaciones agrupadas debe estar entre 1 y 100.");
                }
                yield Integer.toString(max);
            }
            case "SEGURIDAD_MAX_INTENTOS" -> {
                int attempts = parseNumber(value);
                if (attempts < 1 || attempts > 20) {
                    throw new BusinessException("Los intentos fallidos permitidos deben estar entre 1 y 20.");
                }
                yield Integer.toString(attempts);
            }
            case "SEGURIDAD_BLOQUEO_MINUTOS" -> {
                int minutes = parseNumber(value);
                if (minutes < 1 || minutes > 1440) {
                    throw new BusinessException("El bloqueo debe durar entre 1 y 1440 minutos (24 horas).");
                }
                yield Integer.toString(minutes);
            }
            case "SEGURIDAD_LONGITUD_MINIMA_CLAVE" -> {
                int length = parseNumber(value);
                if (length < 8 || length > 100) {
                    throw new BusinessException("La longitud mínima de contraseña debe estar entre 8 y 100 caracteres.");
                }
                yield Integer.toString(length);
            }
            case ACTIVE_TEMPLATE_KEY -> {
                String code = value.toUpperCase(Locale.ROOT);
                if (!templates.existsTemplateCode(code)) {
                    throw new BusinessException("La plantilla indicada no existe en la sección Plantilla.");
                }
                yield code;
            }
            default -> value;
        };
    }

    private static int parseNumber(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException invalid) {
            throw new BusinessException("El parámetro requiere un número entero.");
        }
    }
}
