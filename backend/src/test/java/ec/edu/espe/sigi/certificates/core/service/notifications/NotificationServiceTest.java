/**
 * Archivo: NotificationServiceTest.java. Modulo: certificados.
 * Pruebas del catalogo de avisos por accion, destinatarios, claves idempotentes y bandeja.
 */
package ec.edu.espe.sigi.certificates.core.service.notifications;

import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.notifications.NotificationCode;
import ec.edu.espe.sigi.certificates.core.repository.notifications.NotificationRepository;
import ec.edu.espe.sigi.certificates.core.repository.notifications.NotificationRepository.Recipient;
import ec.edu.espe.sigi.certificates.core.repository.notifications.NotificationRepository.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-01T15:00:00Z");
    private static final LocalDateTime AT = LocalDateTime.of(2026, 6, 1, 10, 0);

    @Mock
    private NotificationRepository repository;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void verifyRow(long personId, String code, String title, String message, Long caseId,
                           Long requestId, String entity, String entityId, String route, String key) {
        verify(repository).insert(eq(personId), eq(code), eq(title), eq(message), eq(caseId), eq(requestId),
                eq(entity), eq(entityId), eq(route), eq(key), eq(AT));
    }

    @Test
    void caseCreatedNotifiesAssignersExcludingActor() {
        when(repository.recipientsByPermission(NotificationService.ASSIGN_CASE, 7601L))
                .thenReturn(List.of(new Recipient(7602L, "Directora")));

        service.caseCreated(12L, "Solicitud de constancia", 7601L);

        verifyRow(7602L, "CASE_CREATED", "Nuevo caso externo",
                "El caso N.º 12 («Solicitud de constancia») está pendiente de asignación.",
                12L, null, "CASO_ADMINISTRATIVO", "12", "/certificados/casos/12", "CASE_CREATED:12");
    }

    @Test
    void assignmentNotifiesAssignedAnalystAndReception() {
        when(repository.recipientsByPermission(NotificationService.REGISTER_EXTERNAL_CASE, 7602L))
                .thenReturn(List.of(new Recipient(7601L, "Recepción")));

        service.caseAssigned(12L, 7603L, 7602L);

        verifyRow(7603L, "CASE_ASSIGNED", "Caso asignado",
                "Se te asignó el caso N.º 12 para su atención.", 12L, null, "CASO_ADMINISTRATIVO", "12",
                "/certificados/casos/12", "CASE_ASSIGNED:12");
        verifyRow(7601L, "CASE_ASSIGNED", "Caso asignado",
                "El caso N.º 12 fue asignado a un analista.", 12L, null, "CASO_ADMINISTRATIVO", "12",
                "/certificados/casos/12", "CASE_ASSIGNED:12");
        verify(repository, never()).insert(eq(7602L), anyString(), anyString(), anyString(), any(), any(),
                anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void reviewOutcomesNotifyDirectorsAndReception() {
        when(repository.recipientsByPermission(eq(NotificationService.VIEW_EXTERNAL_CASES), anyLong()))
                .thenReturn(List.of(new Recipient(7602L, "Directora")));
        when(repository.recipientsByPermission(eq(NotificationService.CONFIRM_SIGNATURE), anyLong()))
                .thenReturn(List.of(new Recipient(7602L, "Directora")));
        when(repository.recipientsByPermission(eq(NotificationService.REGISTER_EXTERNAL_CASE), anyLong()))
                .thenReturn(List.of(new Recipient(7601L, "Recepción")));

        service.requestPendingSignature(12L, 9101L, 1L, 7603L);
        verifyRow(7602L, "PENDING_SIGNATURE", "Firma pendiente",
                "La solicitud N.º 9101 del caso 12 está pendiente de firma.", 12L, 9101L, "SOLICITUD",
                "9101", "/certificados/firmas", "PENDING_SIGNATURE:9101:1");

        service.requestObserved(12L, 9101L, 1L, 7603L);
        verifyRow(7602L, "REQUEST_OBSERVED", "Solicitud observada",
                "La solicitud N.º 9101 del caso 12 fue observada.", 12L, 9101L, "SOLICITUD", "9101",
                "/certificados/casos/12", "OBSERVED:9101:1");

        service.requestDenied(12L, 9102L, 2L, 7603L);
        verifyRow(7602L, "REQUEST_DENIED", "Solicitud no emitida",
                "La solicitud N.º 9102 del caso 12 fue denegada.", 12L, 9102L, "SOLICITUD", "9102",
                "/certificados/casos/12", "DENIED:9102:2");
    }

    @Test
    void clarificationAndClosingNotifyDirectors() {
        when(repository.recipientsByPermission(eq(NotificationService.VIEW_EXTERNAL_CASES), anyLong()))
                .thenReturn(List.of(new Recipient(7602L, "Directora")));
        UUID key = UUID.fromString("11111111-1111-1111-1111-111111111111");

        service.clarificationRegistered(12L, 9101L, key, 7603L);
        verifyRow(7602L, "CLARIFICATION_REGISTERED", "Aclaración registrada",
                "Se registró una aclaración para la solicitud N.º 9101 del caso 12.", 12L, 9101L,
                "SOLICITUD", "9101", "/certificados/casos/12", "CLARIFICATION:" + key);

        service.caseClosed(12L, 7603L);
        verifyRow(7602L, "CASE_CLOSED", "Caso cerrado", "El caso N.º 12 fue cerrado.", 12L, null,
                "CASO_ADMINISTRATIVO", "12", "/certificados/casos/12", "CASE_CLOSED:12");
    }

    @Test
    void signedCertificateNotifiesAnalystAndReception() {
        when(repository.recipientsByPermission(NotificationService.REGISTER_EXTERNAL_CASE, 7602L))
                .thenReturn(List.of(new Recipient(7601L, "Recepción")));

        service.certificateSigned(12L, 9101L, 7603L, "CERT-2026-9101", 7602L);

        verifyRow(7603L, "SIGNED_CERTIFICATE", "Certificado firmado",
                "El certificado CERT-2026-9101 del caso 12 ya fue firmado. El PDF está disponible.",
                12L, 9101L, "CERTIFICADO", "CERT-2026-9101", "/certificados/casos/12",
                "SIGNED_CERTIFICATE:9101");
        verifyRow(7601L, "SIGNED_CERTIFICATE", "Certificado firmado",
                "El certificado CERT-2026-9101 del caso 12 fue firmado; el caso puede cerrarse.",
                12L, 9101L, "CERTIFICADO", "CERT-2026-9101", "/certificados/casos/12",
                "SIGNED_CERTIFICATE:9101");
    }

    @Test
    void internalAndGroupedCertificatesNotifyOwner() {
        service.internalCertificateIssued(7101L, 9101L, "CERT-2026-9101");
        verifyRow(7101L, "INTERNAL_CERTIFICATE_ISSUED", "Certificado emitido",
                "Tu certificado CERT-2026-9101 ya está disponible en Mis certificados.", null, 9101L,
                "CERTIFICADO", "CERT-2026-9101", "/certificados", "INTERNAL_CERTIFICATE:9101");

        service.groupedCertificateIssued(7101L, 5L, "CERT-GRUPAL-5", 3);
        verifyRow(7101L, "GROUPED_CERTIFICATE_ISSUED", "Certificado agrupado emitido",
                "Se generó tu certificado CERT-GRUPAL-5 con 3 participación(es).", null, null,
                "CERTIFICADO_GRUPAL", "5", "/certificados", "GROUPED_CERTIFICATE:5");
    }

    @Test
    void accountChangesNotifyTheAffectedUser() {
        service.accountCreated(7101L, "ana");
        verify(repository).insert(eq(7101L), eq("ACCOUNT_CREATED"), eq("Cuenta creada"), anyString(),
                isNull(), isNull(), eq("USUARIO"), eq("ana"), eq("/certificados"), eq("ACCOUNT_CREATED:7101"),
                eq(AT));
        service.accountRolesUpdated(7101L, "ana");
        verifyRow(7101L, "ACCOUNT_ROLES_UPDATED", "Roles actualizados",
                "Los roles de tu cuenta ana fueron actualizados.", null, null, "USUARIO", "ana",
                "/certificados", "ACCOUNT_ROLES:7101:" + NOW.toEpochMilli());
        service.accountStatusUpdated(7101L, "ana", "INACTIVO");
        verifyRow(7101L, "ACCOUNT_STATUS_UPDATED", "Estado de cuenta actualizado",
                "Tu cuenta ana cambió a estado INACTIVO.", null, null, "USUARIO", "ana",
                "/certificados", "ACCOUNT_STATUS:7101:" + NOW.toEpochMilli());
        service.accountPasswordReset(7101L, "ana");
        verifyRow(7101L, "ACCOUNT_PASSWORD_RESET", "Contraseña restablecida",
                "Un administrador restableció la contraseña de tu cuenta ana. Debes cambiarla al ingresar.",
                null, null, "USUARIO", "ana", "/certificados",
                "ACCOUNT_PASSWORD:7101:" + NOW.toEpochMilli());
    }

    @Test
    void disabledNotificationsSkipPersistenceAndRecipientQueries() {
        var disabled = new NotificationService(repository, Clock.fixed(NOW, ZoneOffset.UTC), () -> false);
        disabled.caseCreated(12L, "Solicitud", 7601L);
        disabled.caseAssigned(12L, 7603L, 7602L);
        disabled.internalCertificateIssued(7101L, 9101L, "CERT-2026-9101");
        disabled.groupedCertificateIssued(7101L, 5L, "CERT-GRUPAL-5", 3);
        disabled.accountCreated(7101L, "ana");
        verify(repository, never()).recipientsByPermission(anyString(), anyLong());
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), anyString(), any(), any(),
                anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void inboxMarksReadAndCountsUnread() {
        when(repository.findInbox(7101L)).thenReturn(List.of(new Row(4L, "CASE_ASSIGNED", "Caso asignado",
                "Mensaje", "/certificados/casos/12", 12L, null, LocalDateTime.of(2026, 6, 1, 9, 0), false)));
        when(repository.countAll(7101L)).thenReturn(120L);
        when(repository.countUnread(7101L)).thenReturn(2L);

        var inbox = service.inbox(7101L);
        assertEquals(1, inbox.items().size());
        assertEquals(NotificationCode.CASE_ASSIGNED, inbox.items().get(0).kind());
        assertEquals(120L, inbox.total());
        assertEquals(2L, inbox.unread());
        assertEquals(12L, inbox.items().get(0).caseId());

        when(repository.markRead(7101L, 4L)).thenReturn(true);
        service.markRead(7101L, 4L);
        verify(repository).markRead(7101L, 4L);

        when(repository.markRead(7101L, 99L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.markRead(7101L, 99L));

        when(repository.markAllRead(7101L)).thenReturn(3);
        assertEquals(3, service.markAllRead(7101L));
    }

    @Test
    void truncatesLongMessagesAndSkipsInvalidPeople() {
        when(repository.recipientsByPermission(NotificationService.ASSIGN_CASE, 7601L))
                .thenReturn(List.of(new Recipient(7602L, "Directora")));
        service.caseCreated(12L, "x".repeat(500), 7601L);
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(repository).insert(eq(7602L), eq("CASE_CREATED"), anyString(), message.capture(), eq(12L),
                isNull(), eq("CASO_ADMINISTRATIVO"), eq("12"), eq("/certificados/casos/12"),
                eq("CASE_CREATED:12"), eq(AT));
        assertTrue(message.getValue().length() <= 600);

        service.internalCertificateIssued(0L, 1L, "CERT-1");
        verify(repository, never()).insert(eq(0L), anyString(), anyString(), anyString(), any(), any(),
                anyString(), anyString(), anyString(), anyString(), any());
    }
}
