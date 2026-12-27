package ec.edu.espe.sigi.certificates.core.service.reception;

import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.*;
import ec.edu.espe.sigi.certificates.core.repository.reception.ReceptionRepository;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import jakarta.validation.Validator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.HashSet;
import java.util.List;
import java.util.function.LongSupplier;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/** Sin @Service: el ensamblaje H2 inyecta politica, reloj y transaccion JDBC. */
public class ReceptionService {
    public static final String PERMISSION = "REGISTER_EXTERNAL_CASE";
    private final ReceptionRepository repository;
    private final LongSupplier receptionActor;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final Validator validator;
    private final ec.edu.espe.sigi.certificates.core.repository.administration.AdministrativeCaseRepository analystCases;
    private final ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications;

    public static class Conflict extends RuntimeException {
        public Conflict(String message) { super(message); }
    }
    public ReceptionService(ReceptionRepository repository, LongSupplier receptionActor,
                            PlatformTransactionManager manager, Clock clock, Validator validator) {
        this(repository, receptionActor, manager, clock, validator, null, null);
    }
    public ReceptionService(ReceptionRepository repository, LongSupplier receptionActor,
                            PlatformTransactionManager manager, Clock clock, Validator validator,
                            ec.edu.espe.sigi.certificates.core.repository.administration.AdministrativeCaseRepository analystCases) {
        this(repository, receptionActor, manager, clock, validator, analystCases, null);
    }
    public ReceptionService(ReceptionRepository repository, LongSupplier receptionActor,
                            PlatformTransactionManager manager, Clock clock, Validator validator,
                            ec.edu.espe.sigi.certificates.core.repository.administration.AdministrativeCaseRepository analystCases,
                            ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications) {
        this.repository = repository; this.receptionActor = receptionActor;
        transaction = new TransactionTemplate(manager); this.clock = clock; this.validator = validator;
        this.analystCases = analystCases;
        this.notifications = notifications == null
                ? ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort.NO_OP : notifications;
    }
    public List<ApplicantCandidate> searchApplicants(String query) {
        receptionActor.getAsLong();
        if (query == null || query.isBlank() || query.length() > 100)
            throw new BusinessException("Indica un nombre, cédula, ID, correo o departamento válido para buscar.");
        return repository.searchApplicants(query.trim());
    }
    public Applicant applicant(String identification) {
        receptionActor.getAsLong();
        if (identification == null || identification.isBlank() || identification.length() > 20)
            throw new BusinessException("Indica una identificación válida.");
        var person = repository.applicant(identification.trim());
        if (person == null) throw new ResourceNotFoundException("No se encontró un solicitante disponible para recepción.");
        return person;
    }
    public Result register(UUID key, Create input) {
        long actor = receptionActor.getAsLong();
        if (key == null || input == null || !validator.validate(input).isEmpty())
            throw new BusinessException("Revisa los datos del correo y selecciona al menos una participación.");
        if (new HashSet<>(input.participationIds()).size() != input.participationIds().size())
            throw new BusinessException("No repitas participaciones en la selección.");
        if (input.receivedAt().toInstant().isAfter(clock.instant()))
            throw new BusinessException("La fecha de recepción no puede estar en el futuro.");
        String fingerprint = fingerprint(input);
        try {
            return transaction.execute(status -> {
                if (!repository.lockApplicant(input.personId()))
                    throw new BusinessException("El solicitante no está habilitado para esta recepción.");
                var previous = repository.receipt(key);
                if (previous != null) {
                    if (previous.actorId() != actor || !previous.fingerprint().equals(fingerprint))
                        throw new Conflict("La clave de reintento ya corresponde a otro registro. No cambies los datos al reintentar.");
                    return new Result(false, repository.detail(previous.caseId()));
                }
                for (long participation : input.participationIds()) {
                    if (!repository.available(input.personId(), participation))
                        throw new Conflict("Una participación no pertenece al solicitante o ya tiene una solicitud. Actualiza la consulta.");
                }
                var received = LocalDateTime.ofInstant(input.receivedAt().toInstant(), ZoneId.of("America/Guayaquil"));
                var now = LocalDateTime.ofInstant(clock.instant(), ZoneId.of("America/Guayaquil"));
                long caseId = repository.insertCase(input, received);
                if (analystCases != null && (!analystCases.lockEnabledAnalyst(actor)
                        || analystCases.assign(caseId, actor, actor, now) != 1))
                    throw new Conflict("El analista ya no está habilitado. No se guardó el caso.");
                for (long participation : input.participationIds().stream().sorted().toList())
                    repository.insertRequest(caseId, input.personId(), participation, now);
                repository.insertReceipt(key, actor, fingerprint, caseId, input.sender().trim());
                notifications.caseCreated(caseId, input.subject(), actor);
                return new Result(true, repository.detail(caseId));
            });
        } catch (DataIntegrityViolationException exception) {
            throw new Conflict("Ya existe una solicitud o registro para esta selección. No se guardó un caso parcial.");
        }
    }
    public Detail detail(long caseId, UUID key) {
        long actor = receptionActor.getAsLong();
        if (key == null || caseId <= 0) throw new ResourceNotFoundException("No se encontró el registro.");
        var receipt = repository.receipt(key);
        if (receipt == null || receipt.actorId() != actor || receipt.caseId() != caseId)
            throw new ResourceNotFoundException("No se encontró el registro.");
        return repository.detail(caseId);
    }
    private static String fingerprint(Create input) {
        // Longitudes evitan colisiones de concatenacion; orden de seleccion no es significativo.
        StringBuilder canonical = new StringBuilder();
        for (String value : java.util.List.of(input.personId().toString(), input.sender(), input.subject(),
                input.summary(), input.receivedAt().toInstant().toString(),
                input.participationIds().stream().sorted().toList().toString()))
            canonical.append(value.length()).append(':').append(value);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
