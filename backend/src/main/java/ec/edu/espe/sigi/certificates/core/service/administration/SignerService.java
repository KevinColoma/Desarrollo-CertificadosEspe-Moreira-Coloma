/**
 * Archivo: SignerService.java. Modulo: certificados.
 * Administra el director firmante vigente (imagen BLOB y firma electronica PKCS#12),
 * permite crear o escoger a la persona firmante y expone la firma activa al modulo.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository.P12Data;
import ec.edu.espe.sigi.certificates.core.service.admin.AuditService;
import ec.edu.espe.sigi.certificates.core.service.certificates.PdfDigitalSignatureService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

@Service
public class SignerService {

    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final long MAX_PIXELS = 6_000_000L;
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final String IMAGE_REQUIRED = "La imagen de la firma es obligatoria.";
    private static final String INVALID_BASE64 = "La imagen de la firma no está codificada en base64 válida.";
    private static final String P12_BASE64 = "La firma electrónica no está codificada en base64 válida.";
    private static final String P12_SIZE = "La firma electrónica debe ser un archivo .p12 de máximo 1 MB.";
    private static final String SIGNER_ENTITY = "DIRECTOR_FIRMANTE";

    private final SignerRepository repository;
    private final AuditService audit;
    private final Clock clock;
    private final ElectronicSignatureService electronicSignature;
    private final PdfDigitalSignatureService pdfSigner;

    public SignerService(SignerRepository repository, AuditService audit, Clock clock,
                         ElectronicSignatureService electronicSignature, PdfDigitalSignatureService pdfSigner) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
        this.electronicSignature = electronicSignature;
        this.pdfSigner = pdfSigner;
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

    public byte[] signPdf(byte[] pdf, Instant signedAt, Long directorSignerId) {
        if (pdf == null) {
            throw new PdfGenerationException();
        }
        if (directorSignerId == null || signedAt == null) {
            return pdf;
        }
        var stored = repository.findEncryptedP12BySignerId(directorSignerId);
        if (stored.isEmpty()) {
            return pdf;
        }
        try {
            var identity = electronicSignature.loadForSigning(stored.get().archive(), stored.get().password(),
                    signedAt);
            return pdfSigner.sign(pdf, identity, signedAt);
        } catch (RuntimeException failure) {
            throw new PdfGenerationException();
        }
    }

    @Transactional
    public SignerDTO.Summary create(SignerDTO.CreateRequest request, String username, String ip) {
        if (request == null || request.startDate() == null) {
            throw new BusinessException("Indica la persona firmante y la fecha de inicio de vigencia.");
        }
        String position = validatePosition(request.position());
        validateStartDate(request.startDate(), LocalDate.now(clock.withZone(ZONE)));
        long personId = resolvePersonForCreate(request.personId(), request.newPerson(), username, ip);
        byte[] image = decodeImage(request.imageBase64());
        String contentType = detectContentType(image);
        validateContentType(request.contentType(), contentType);
        validateImage(image);
        P12Data p12 = buildP12(request.electronicSignature());
        var activeStart = repository.activeStartDateForUpdate();
        if (activeStart.isPresent()) {
            if (!request.startDate().isAfter(activeStart.get())) {
                throw new BusinessException("La fecha de inicio debe ser posterior al inicio del firmante vigente ("
                        + activeStart.get() + ").");
            }
            var active = repository.findActive().orElseThrow();
            repository.closeActive(active.id(), request.startDate());
        }
        long id = repository.insert(personId, position, request.startDate(), contentType, image);
        if (p12 != null && repository.updateP12(id, p12) != 1) {
            throw new BusinessException("No se pudo registrar la firma electrónica del firmante.");
        }
        audit.writeEvent(username, null, "FIRMANTE_REGISTRADO", SIGNER_ENTITY, Long.toString(id),
                "Firmante registrado para persona " + personId, ip);
        if (p12 != null) {
            audit.writeEvent(username, null, "FIRMA_ELECTRONICA_REGISTRADA", SIGNER_ENTITY, Long.toString(id),
                    "Firma electrónica registrada: " + p12.holder() + " (" + p12.fingerprint() + ")", ip);
        }
        return repository.findById(id).orElseThrow();
    }

    @Transactional
    public SignerDTO.Summary update(long id, SignerDTO.UpdateRequest request, String username, String ip) {
        var signer = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Firmante no encontrado."));
        if (!"ACTIVO".equals(signer.status())) {
            throw new BusinessException("Solo se puede modificar el firmante vigente.");
        }
        if (request == null) {
            throw new BusinessException("Indica los datos del firmante.");
        }
        String position = validatePosition(request.position() == null ? signer.position() : request.position());
        LocalDate startDate = request.startDate() == null ? signer.startDate() : request.startDate();
        validateUpdateStartDate(id, startDate);
        long personId = resolvePersonForUpdate(signer.personId(), request.personId(), request.newPerson(),
                username, ip);
        boolean identityChanged = personId != signer.personId() || !position.equals(signer.position())
                || !startDate.equals(signer.startDate());
        if (identityChanged && repository.updateSigner(id, personId, position, startDate) != 1) {
            throw new BusinessException("No se pudo actualizar el firmante.");
        }
        updateImageIfPresent(id, request.contentType(), request.imageBase64());
        updateP12IfPresent(id, request, signer, username, ip);
        audit.writeEvent(username, null, "FIRMANTE_ACTUALIZADO", SIGNER_ENTITY, Long.toString(id),
                "Firmante actualizado para persona " + personId, ip);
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
        audit.writeEvent(username, null, "FIRMANTE_DESACTIVADO", SIGNER_ENTITY, Long.toString(id),
                "Vigencia finalizada el " + end, ip);
        return repository.findById(id).orElseThrow();
    }

    private long resolvePersonForCreate(Long personId, SignerDTO.NewPerson newPerson, String username, String ip) {
        if (personId != null && newPerson != null) {
            throw new BusinessException("Selecciona una persona existente o crea una nueva, no ambas.");
        }
        if (newPerson != null) {
            return createPerson(newPerson, username, ip);
        }
        if (personId == null) {
            throw new BusinessException("Indica la persona firmante o crea una nueva.");
        }
        if (!repository.personExists(personId)) {
            throw new ResourceNotFoundException("La persona seleccionada no existe.");
        }
        return personId;
    }

    private long resolvePersonForUpdate(long currentPersonId, Long personId, SignerDTO.NewPerson newPerson,
                                        String username, String ip) {
        if (personId != null && newPerson != null) {
            throw new BusinessException("Selecciona una persona existente o crea una nueva, no ambas.");
        }
        if (newPerson != null) {
            return createPerson(newPerson, username, ip);
        }
        if (personId == null || personId == currentPersonId) {
            return currentPersonId;
        }
        if (!repository.personExists(personId)) {
            throw new ResourceNotFoundException("La persona seleccionada no existe.");
        }
        return personId;
    }

    private long createPerson(SignerDTO.NewPerson raw, String username, String ip) {
        SignerDTO.NewPerson person = validateNewPerson(raw);
        if (repository.identificationExists(person.identification(), 0)) {
            throw new BusinessException("Ya existe una persona con esa cédula.");
        }
        if (person.teacherId() != null && repository.teacherIdExists(person.teacherId(), 0)) {
            throw new BusinessException("Ya existe una persona con ese ID docente.");
        }
        long id;
        try {
            id = repository.insertPerson(person);
        } catch (DataIntegrityViolationException duplicate) {
            throw new BusinessException("Ya existe una persona con esa cédula o ID docente.");
        }
        audit.writeEvent(username, id, "PERSONA_CREADA", "PERSONA", Long.toString(id),
                "Persona creada para firmante: " + person.firstNames() + " " + person.lastNames(), ip);
        return id;
    }

    private void updateImageIfPresent(long id, String declaredContentType, String imageBase64) {
        if (imageBase64 == null || imageBase64.isBlank()) {
            return;
        }
        byte[] image = decodeImage(imageBase64);
        String contentType = detectContentType(image);
        validateContentType(declaredContentType, contentType);
        validateImage(image);
        if (repository.updateImage(id, contentType, image) != 1) {
            throw new BusinessException("No se pudo actualizar la imagen de la firma.");
        }
    }

    private void updateP12IfPresent(long id, SignerDTO.UpdateRequest request, SignerDTO.Summary signer,
                                    String username, String ip) {
        boolean upload = request.electronicSignature() != null
                && request.electronicSignature().base64() != null
                && !request.electronicSignature().base64().isBlank();
        boolean remove = Boolean.TRUE.equals(request.removeElectronicSignature());
        if (upload && remove) {
            throw new BusinessException("No puedes adjuntar y quitar la firma electrónica al mismo tiempo.");
        }
        if (upload) {
            P12Data data = buildP12(request.electronicSignature());
            if (data == null || repository.updateP12(id, data) != 1) {
                throw new BusinessException("No se pudo actualizar la firma electrónica del firmante.");
            }
            audit.writeEvent(username, null, "FIRMA_ELECTRONICA_REGISTRADA", SIGNER_ENTITY, Long.toString(id),
                    "Firma electrónica actualizada: " + data.holder() + " (" + data.fingerprint() + ")", ip);
            return;
        }
        if (remove && signer.electronicSignature() != null) {
            if (repository.clearP12(id) != 1) {
                throw new BusinessException("No se pudo quitar la firma electrónica del firmante.");
            }
            audit.writeEvent(username, null, "FIRMA_ELECTRONICA_ELIMINADA", SIGNER_ENTITY, Long.toString(id),
                    "Firma electrónica eliminada del firmante", ip);
        }
    }

    private P12Data buildP12(SignerDTO.P12Upload upload) {
        if (upload == null || upload.base64() == null || upload.base64().isBlank()) {
            return null;
        }
        byte[] p12 = decodeBase64(upload.base64(), ElectronicSignatureService.MAX_P12_BYTES,
                P12_SIZE, P12_BASE64);
        if (upload.password() == null || upload.password().isEmpty()) {
            throw new BusinessException("Indica la contraseña del archivo .p12.");
        }
        char[] password = upload.password().toCharArray();
        try {
            var stored = electronicSignature.store(p12, password);
            var info = stored.info();
            return new P12Data(stored.encryptedArchive(), stored.encryptedPassword(), info.alias(),
                    info.holder(), info.issuer(), info.serial(), info.fingerprint(), info.validFrom(),
                    info.validTo(), LocalDateTime.now(clock.withZone(ZONE)));
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void validateUpdateStartDate(long id, LocalDate startDate) {
        validateStartDate(startDate, LocalDate.now(clock.withZone(ZONE)));
        LocalDate latestEnd = repository.latestEndDateExcluding(id);
        if (latestEnd != null && startDate.isBefore(latestEnd)) {
            throw new BusinessException("La fecha de inicio no puede ser anterior al fin de vigencia del firmante anterior ("
                    + latestEnd + ").");
        }
    }

    private static void validateStartDate(LocalDate startDate, LocalDate today) {
        if (startDate.isAfter(today)) {
            throw new BusinessException("La fecha de inicio de vigencia no puede ser futura.");
        }
    }

    private static String validatePosition(String position) {
        String text = position == null ? "" : position.trim();
        if (text.length() < 3 || text.length() > 150) {
            throw new BusinessException("El cargo del firmante debe tener entre 3 y 150 caracteres.");
        }
        return text;
    }

    private static SignerDTO.NewPerson validateNewPerson(SignerDTO.NewPerson raw) {
        if (raw == null) {
            throw new BusinessException("Completa los datos de la nueva persona.");
        }
        String identification = trimToEmpty(raw.identification());
        if (!identification.matches("[A-Za-z0-9._-]{3,20}")) {
            throw new BusinessException("La cédula o identificación debe tener entre 3 y 20 caracteres válidos.");
        }
        String firstNames = validatePersonName(raw.firstNames(), "Los nombres");
        String lastNames = validatePersonName(raw.lastNames(), "Los apellidos");
        String email = optionalText(raw.email(), 255, "El correo");
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new BusinessException("El correo de la persona no tiene un formato válido.");
        }
        String department = optionalText(raw.department(), 150, "El departamento");
        String teacherId = optionalText(raw.teacherId(), 50, "El ID docente");
        if (teacherId != null && teacherId.length() < 2) {
            throw new BusinessException("El ID docente debe tener al menos 2 caracteres.");
        }
        return new SignerDTO.NewPerson(identification, teacherId, firstNames, lastNames, email, department);
    }

    private static String validatePersonName(String value, String label) {
        String text = trimToEmpty(value);
        if (text.length() < 2 || text.length() > 150) {
            throw new BusinessException(label + " deben tener entre 2 y 150 caracteres.");
        }
        return text;
    }

    private static String optionalText(String value, int max, String label) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (text.length() > max) {
            throw new BusinessException(label + " admite hasta " + max + " caracteres.");
        }
        return text;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static void validateContentType(String declared, String detected) {
        if (declared != null && !declared.isBlank() && !declared.equalsIgnoreCase(detected)) {
            throw new BusinessException("El tipo de archivo declarado no coincide con la imagen enviada.");
        }
    }

    private static byte[] decodeImage(String base64) {
        if (base64 == null || base64.isBlank()) {
            throw new BusinessException(IMAGE_REQUIRED);
        }
        return decodeBase64(base64, MAX_IMAGE_BYTES,
                "La imagen de la firma debe pesar como máximo 5 MB.", INVALID_BASE64);
    }

    private static byte[] decodeBase64(String base64, int maxBytes, String sizeMessage, String formatMessage) {
        String payload = base64.trim();
        int comma = payload.indexOf(',');
        if (payload.startsWith("data:") && comma > 0) {
            payload = payload.substring(comma + 1);
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(payload);
            if (decoded.length == 0 || decoded.length > maxBytes) {
                throw new BusinessException(sizeMessage);
            }
            return decoded;
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException(formatMessage);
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
