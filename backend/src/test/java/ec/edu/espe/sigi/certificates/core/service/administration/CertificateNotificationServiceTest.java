/**
 * Archivo: CertificateNotificationServiceTest.java. Modulo: certificados.
 * Bandeja personal: titular de la sesion y respeto al parametro NOTIFICACIONES_HABILITADAS.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.CertificateNotificationDTO.Inbox;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.notifications.NotificationCode;
import ec.edu.espe.sigi.certificates.core.service.notifications.NotificationService;
import ec.edu.espe.sigi.certificates.security.LocalPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CertificateNotificationServiceTest {

    private final NotificationService notifications = mock(NotificationService.class);
    private boolean enabled = true;

    @BeforeEach
    void setUp() {
        var principal = new LocalPrincipal("carlos.andrade", 7101L, "Carlos Andrade", "c@espe.edu.ec",
                List.of("DOCENTE"), List.of("VIEW_OWN_INTERNAL_REQUESTS"), false);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("VIEW_OWN_INTERNAL_REQUESTS"))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private CertificateNotificationService service() {
        return new CertificateNotificationService(notifications, () -> enabled);
    }

    @Test
    void inboxAndReadActionsUseTheSignedInPersonWhenEnabled() {
        var inbox = new Inbox(List.of(new ec.edu.espe.sigi.certificates.core.dto.administration
                .CertificateNotificationDTO.Item(4L, NotificationCode.CASE_ASSIGNED, "Caso asignado", "Mensaje",
                "/certificados/casos/12", 12L, null, LocalDateTime.of(2026, 6, 1, 9, 0), false)), 1L, 1L);
        when(notifications.inbox(7101L)).thenReturn(inbox);

        assertEquals(inbox, service().inbox());
        service().markRead(4L);
        verify(notifications).markRead(7101L, 4L);
        service().markAllRead();
        verify(notifications).markAllRead(7101L);

        doThrow(new ResourceNotFoundException("No se encontró la notificación."))
                .when(notifications).markRead(7101L, 99L);
        assertThrows(ResourceNotFoundException.class, () -> service().markRead(99L));
    }

    @Test
    void disabledNotificationsReturnAnEmptyInboxAndIgnoreReadActions() {
        enabled = false;
        var empty = service().inbox();
        assertTrue(empty.items().isEmpty());
        assertEquals(0L, empty.total());
        assertEquals(0L, empty.unread());

        service().markRead(4L);
        service().markAllRead();
        verifyNoInteractions(notifications);
    }
}
