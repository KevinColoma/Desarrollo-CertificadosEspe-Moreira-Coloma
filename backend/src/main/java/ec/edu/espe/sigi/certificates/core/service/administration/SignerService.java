/**
 * Archivo: SignerService.java. Modulo: certificados.
 * Administra el director firmante vigente (imagen BLOB) y expone la firma activa al modulo.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository;
import ec.edu.espe.sigi.certificates.core.service.admin.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

@Service
public class SignerService {

    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final long MAX_PIXELS = 6_000_000L;
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

    private final SignerRepository repository;
    private final AuditService audit;
    private final Clock clock;

    public SignerService(SignerRepository repository, AuditService audit, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
    }

    public Optional<SignerDTO.Active> currentActive() {
        return repository.findActive();
    }

    public List<SignerDTO.Summary> list() {
        return repository.findAll();
    }

    public List<SignerDTO.PersonOption> searchPersons(String query) {
        return repository.searchPersons(query);
    }

    public byte[] activeImage() {
        return repository.findActive().map(SignerDTO.Active::image).orElse(null);
    }

    @Transactional
    public SignerDTO.Summary create(SignerDTO.CreateRequest request, String username, String ip) {
        if (request == null || request.personId() == null || request.startDate() == null) {
            throw new BusinessException("Indica la persona firmante y la fecha de inicio de vigencia.");
        }
        String position = request.position() == null ? "" : request.position().trim();
        if (position.length() < 3 || position.length() > 150) {
            throw new BusinessException("El cargo del firmante debe tener entre 3 y 150 caracteres.");
        }
        LocalDate today = LocalDate.now(clock.withZone(ZONE));
        if (request.startDate().isAfter(today)) {
            throw new BusinessException("La fecha de inicio de vigencia no puede ser futura.");
        }
        if (!repository.personExists(request.personId())) {
            throw new ResourceNotFoundException("La persona seleccionada no existe.");
        }
        byte[] image = decodeImage(request.imageBase64());
        String contentType = detectContentType(image);
        if (request.contentType() != null && !request.contentType().isBlank()
                && !request.contentType().equalsIgnoreCase(contentType)) {
            throw new BusinessException("El tipo de archivo declarado no coincide con la imagen enviada.");
        }
        validateImage(image);
        var activeStart = repository.activeStartDateForUpdate();
        if (activeStart.isPresent()) {
            if (!request.startDate().isAfter(activeStart.get())) {
                throw new BusinessException("La fecha de inicio debe ser posterior al inicio del firmante vigente ("
                        + activeStart.get() + ").");
            }
            var active = repository.findActive().orElseThrow();
            repository.closeActive(active.id(), request.startDate());
        }
        long id = repository.insert(request.personId(), position, request.startDate(), contentType, image);
        audit.writeEvent(username, null, "FIRMANTE_REGISTRADO", "DIRECTOR_FIRMANTE", Long.toString(id),
                "Firmante registrado para persona " + request.personId(), ip);
        return repository.findById(id).orElseThrow();
    }

    @Transactional
    public SignerDTO.Summary deactivate(long id, String username, String ip) {
        var signer = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Firmante no encontrado."));
        if (!"ACTIVO".equals(signer.status())) {
            throw new BusinessException("El firmante ya está inactivo.");
        }
        LocalDate today = LocalDate.now(clock.withZone(ZONE));
        LocalDate end = today.isAfter(signer.startDate()) ? today : signer.startDate().plusDays(1);
        if (repository.closeActive(id, end) != 1) {
            throw new BusinessException("No se pudo finalizar la vigencia del firmante.");
        }
        audit.writeEvent(username, null, "FIRMANTE_DESACTIVADO", "DIRECTOR_FIRMANTE", Long.toString(id),
                "Vigencia finalizada el " + end, ip);
        return repository.findById(id).orElseThrow();
    }

    private static byte[] decodeImage(String base64) {
        if (base64 == null || base64.isBlank()) {
            throw new BusinessException("La imagen de la firma es obligatoria.");
        }
        String payload = base64.trim();
        int comma = payload.indexOf(',');
        if (payload.startsWith("data:") && comma > 0) {
            payload = payload.substring(comma + 1);
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(payload);
            if (decoded.length == 0 || decoded.length > MAX_IMAGE_BYTES) {
                throw new BusinessException("La imagen de la firma debe pesar como máximo 5 MB.");
            }
            return decoded;
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException("La imagen de la firma no está codificada en base64 válida.");
        }
    }

    private static String detectContentType(byte[] image) {
        if (image.length > 8 && (image[0] & 0xFF) == 0x89 && image[1] == 'P' && image[2] == 'N' && image[3] == 'G') {
            return "image/png";
        }
        if (image.length > 3 && (image[0] & 0xFF) == 0xFF && (image[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        throw new BusinessException("La firma debe ser una imagen PNG o JPEG.");
    }

    private static void validateImage(byte[] image) {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new BusinessException("La imagen de la firma no es válida.");
            }
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > MAX_PIXELS) {
                    throw new BusinessException("Las dimensiones de la imagen de firma no son válidas.");
                }
            } finally {
                reader.dispose();
            }
        } catch (BusinessException failure) {
            throw failure;
        } catch (Exception invalid) {
            throw new BusinessException("No se pudo leer la imagen de la firma.");
        }
    }
}
