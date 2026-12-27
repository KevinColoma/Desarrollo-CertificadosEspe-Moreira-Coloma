/**
 * Archivo: NotificationService.java. Modulo: certificados.
 * Persiste avisos personales idempotentes para cada accion relevante del flujo.
 */
package ec.edu.espe.sigi.certificates.core.service.notifications;

import ec.edu.espe.sigi.certificates.core.dto.administration.CertificateNotificationDTO.Inbox;
import ec.edu.espe.sigi.certificates.core.dto.administration.CertificateNotificationDTO.Item;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.notifications.NotificationCode;
import ec.edu.espe.sigi.certificates.core.repository.notifications.NotificationRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

public class NotificationService implements NotificationPort {

    static final String ASSIGN_CASE = "ASSIGN_EXTERNAL_CASE";
    static final String VIEW_EXTERNAL_CASES = "VIEW_EXTERNAL_CASES";
    static final String CONFIRM_SIGNATURE = "CONFIRM_EXTERNAL_SIGNATURE";
    static final String REGISTER_EXTERNAL_CASE = "REGISTER_EXTERNAL_CASE";
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final int MAX_TITLE = 150;
    private static final int MAX_MESSAGE = 600;
    private static final String CASES_ROUTE = "/certificados/casos/";
    private static final String SIGNATURES_ROUTE = "/certificados/firmas";
    private static final String CERTIFICATES_ROUTE = "/certificados";

    private final NotificationRepository repository;
    private final Clock clock;
    private final BooleanSupplier enabled;

    public NotificationService(NotificationRepository repository, Clock clock) {
        this(repository, clock, () -> true);
    }

    public NotificationService(NotificationRepository repository, Clock clock, BooleanSupplier enabled) {
        this.repository = repository;
        this.clock = clock;
        this.enabled = enabled == null ? () -> true : enabled;
    }

    @Override
    public void caseCreated(long caseId, String subject, long actorPersonId) {
        String suffix = subject == null || subject.isBlank() ? ""
                : " («" + truncate(subject.trim(), 120) + "»)";
        broadcast(Set.of(ASSIGN_CASE), actorPersonId, NotificationCode.CASE_CREATED, "Nuevo caso externo",
                "El caso N.º " + caseId + suffix + " está pendiente de asignación.", caseRoute(caseId),
                caseId, null, "CASO_ADMINISTRATIVO", Long.toString(caseId), "CASE_CREATED:" + caseId);
    }

    @Override
    public void caseAssigned(long caseId, long analystPersonId, long actorPersonId) {
        sendToPerson(analystPersonId, actorPersonId, NotificationCode.CASE_ASSIGNED, "Caso asignado",
                "Se te asignó el caso N.º " + caseId + " para su atención.", caseRoute(caseId), caseId,
                null, "CASO_ADMINISTRATIVO", Long.toString(caseId), "CASE_ASSIGNED:" + caseId);
        broadcast(Set.of(REGISTER_EXTERNAL_CASE), actorPersonId, NotificationCode.CASE_ASSIGNED,
                "Caso asignado", "El caso N.º " + caseId + " fue asignado a un analista.", caseRoute(caseId),
                caseId, null, "CASO_ADMINISTRATIVO", Long.toString(caseId), "CASE_ASSIGNED:" + caseId);
    }

    @Override
    public void caseStarted(long caseId, long actorPersonId) {
        broadcast(Set.of(VIEW_EXTERNAL_CASES), actorPersonId, NotificationCode.CASE_STARTED,
                "Caso en revisión", "El analista inició la atención del caso N.º " + caseId + ".",
                caseRoute(caseId), caseId, null, "CASO_ADMINISTRATIVO", Long.toString(caseId),
                "CASE_STARTED:" + caseId);
    }

    @Override
    public void requestPendingSignature(long caseId, long requestId, long reviewId, long actorPersonId) {
        broadcast(Set.of(CONFIRM_SIGNATURE), actorPersonId, NotificationCode.PENDING_SIGNATURE,
                "Firma pendiente", "La solicitud N.º " + requestId + " del caso " + caseId
                        + " está pendiente de firma.", SIGNATURES_ROUTE, caseId, requestId, "SOLICITUD",
                Long.toString(requestId), "PENDING_SIGNATURE:" + requestId + ":" + reviewId);
    }

    @Override
    public void requestObserved(long caseId, long requestId, long reviewId, long actorPersonId) {
        broadcast(Set.of(VIEW_EXTERNAL_CASES, REGISTER_EXTERNAL_CASE), actorPersonId,
                NotificationCode.REQUEST_OBSERVED, "Solicitud observada", "La solicitud N.º " + requestId
                        + " del caso " + caseId + " fue observada.", caseRoute(caseId), caseId, requestId,
                "SOLICITUD", Long.toString(requestId), "OBSERVED:" + requestId + ":" + reviewId);
    }

    @Override
    public void requestDenied(long caseId, long requestId, long reviewId, long actorPersonId) {
        broadcast(Set.of(VIEW_EXTERNAL_CASES, REGISTER_EXTERNAL_CASE), actorPersonId,
                NotificationCode.REQUEST_DENIED, "Solicitud no emitida", "La solicitud N.º " + requestId
                        + " del caso " + caseId + " fue denegada.", caseRoute(caseId), caseId, requestId,
                "SOLICITUD", Long.toString(requestId), "DENIED:" + requestId + ":" + reviewId);
    }

    @Override
    public void clarificationRegistered(long caseId, long requestId, UUID retryKey, long actorPersonId) {
        broadcast(Set.of(VIEW_EXTERNAL_CASES), actorPersonId, NotificationCode.CLARIFICATION_REGISTERED,
                "Aclaración registrada", "Se registró una aclaración para la solicitud N.º " + requestId
                        + " del caso " + caseId + ".", caseRoute(caseId), caseId, requestId, "SOLICITUD",
                Long.toString(requestId), "CLARIFICATION:" + retryKey);
    }

    @Override
    public void certificateSigned(long caseId, long requestId, long analystPersonId, String identifier,
                                  long actorPersonId) {
        String code = identifier == null ? "del caso " + caseId : identifier;
        sendToPerson(analystPersonId, actorPersonId, NotificationCode.SIGNED_CERTIFICATE,
                "Certificado firmado", "El certificado " + code + " del caso " + caseId
                        + " ya fue firmado. El PDF está disponible.", caseRoute(caseId), caseId, requestId,
                "CERTIFICADO", code, "SIGNED_CERTIFICATE:" + requestId);
        broadcast(Set.of(REGISTER_EXTERNAL_CASE), actorPersonId, NotificationCode.SIGNED_CERTIFICATE,
                "Certificado firmado", "El certificado " + code + " del caso " + caseId
                        + " fue firmado; el caso puede cerrarse.", caseRoute(caseId), caseId, requestId,
                "CERTIFICADO", code, "SIGNED_CERTIFICATE:" + requestId);
    }

    @Override
    public void caseClosed(long caseId, long actorPersonId) {
        broadcast(Set.of(VIEW_EXTERNAL_CASES, REGISTER_EXTERNAL_CASE), actorPersonId,
                NotificationCode.CASE_CLOSED, "Caso cerrado", "El caso N.º " + caseId + " fue cerrado.",
                caseRoute(caseId), caseId, null, "CASO_ADMINISTRATIVO", Long.toString(caseId),
                "CASE_CLOSED:" + caseId);
    }

    @Override
    public void internalCertificateIssued(long ownerPersonId, long requestId, String identifier) {
        sendToPerson(ownerPersonId, 0, NotificationCode.INTERNAL_CERTIFICATE_ISSUED, "Certificado emitido",
                "Tu certificado " + identifier + " ya está disponible en Mis certificados.",
                CERTIFICATES_ROUTE, null, requestId, "CERTIFICADO", identifier,
                "INTERNAL_CERTIFICATE:" + requestId);
    }

    @Override
    public void groupedCertificateIssued(long ownerPersonId, long groupedId, String identifier, int itemCount) {
        sendToPerson(ownerPersonId, 0, NotificationCode.GROUPED_CERTIFICATE_ISSUED,
                "Certificado agrupado emitido", "Se generó tu certificado " + identifier + " con "
                        + itemCount + " participación(es).", CERTIFICATES_ROUTE, null, null, "CERTIFICADO_GRUPAL",
                Long.toString(groupedId), "GROUPED_CERTIFICATE:" + groupedId);
    }

    @Override
    public void accountCreated(long personId, String username) {
        sendToPerson(personId, 0, NotificationCode.ACCOUNT_CREATED, "Cuenta creada",
                "Tu cuenta " + username + " fue creada. Cambia tu contraseña en el primer acceso.",
                CERTIFICATES_ROUTE, null, null, "USUARIO", username, "ACCOUNT_CREATED:" + personId);
    }

    @Override
    public void accountRolesUpdated(long personId, String username) {
        sendToPerson(personId, 0, NotificationCode.ACCOUNT_ROLES_UPDATED, "Roles actualizados",
                "Los roles de tu cuenta " + username + " fueron actualizados.", CERTIFICATES_ROUTE,
                null, null, "USUARIO", username,
                "ACCOUNT_ROLES:" + personId + ":" + clock.millis());
    }

    @Override
    public void accountStatusUpdated(long personId, String username, String status) {
        sendToPerson(personId, 0, NotificationCode.ACCOUNT_STATUS_UPDATED, "Estado de cuenta actualizado",
                "Tu cuenta " + username + " cambió a estado " + status + ".", CERTIFICATES_ROUTE,
                null, null, "USUARIO", username,
                "ACCOUNT_STATUS:" + personId + ":" + clock.millis());
    }

    @Override
    public void accountPasswordReset(long personId, String username) {
        sendToPerson(personId, 0, NotificationCode.ACCOUNT_PASSWORD_RESET, "Contraseña restablecida",
                "Un administrador restableció la contraseña de tu cuenta " + username
                        + ". Debes cambiarla al ingresar.", CERTIFICATES_ROUTE, null, null, "USUARIO",
                username, "ACCOUNT_PASSWORD:" + personId + ":" + clock.millis());
    }

    public Inbox inbox(long personId) {
        var items = repository.findInbox(personId).stream().map(row -> new Item(row.id(),
                NotificationCode.valueOf(row.code()), row.title(), row.message(), row.route(), row.caseId(),
                row.requestId(), row.createdAt(), row.read())).toList();
        return new Inbox(items, repository.countAll(personId), repository.countUnread(personId));
    }

    public void markRead(long personId, long notificationId) {
        if (!repository.markRead(personId, notificationId)) {
            throw new ResourceNotFoundException("No se encontró la notificación.");
        }
    }

    public int markAllRead(long personId) {
        return repository.markAllRead(personId);
    }

    private void broadcast(Collection<String> permissions, long excludePersonId, NotificationCode code,
                           String title, String message, String route, Long caseId, Long requestId,
                           String entity, String entityId, String idempotencyKey) {
        if (!enabled.getAsBoolean()) {
            return;
        }
        Set<Long> recipients = new LinkedHashSet<>();
        for (String permission : permissions) {
            for (var recipient : repository.recipientsByPermission(permission, excludePersonId)) {
                recipients.add(recipient.personId());
            }
        }
        for (Long personId : recipients) {
            if (personId != excludePersonId) {
                persist(personId, code, title, message, route, caseId, requestId, entity, entityId,
                        idempotencyKey);
            }
        }
    }

    private void sendToPerson(long personId, long excludePersonId, NotificationCode code, String title,
                              String message, String route, Long caseId, Long requestId, String entity,
                              String entityId, String idempotencyKey) {
        if (!enabled.getAsBoolean() || personId <= 0 || personId == excludePersonId) {
            return;
        }
        persist(personId, code, title, message, route, caseId, requestId, entity, entityId, idempotencyKey);
    }

    private void persist(long personId, NotificationCode code, String title, String message, String route,
                         Long caseId, Long requestId, String entity, String entityId, String idempotencyKey) {
        repository.insert(personId, code.name(), truncate(title, MAX_TITLE), truncate(message, MAX_MESSAGE),
                caseId, requestId, entity, entityId, route, truncate(idempotencyKey, 160),
                LocalDateTime.now(clock.withZone(ZONE)));
    }

    private static String caseRoute(long caseId) {
        return CASES_ROUTE + caseId;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
