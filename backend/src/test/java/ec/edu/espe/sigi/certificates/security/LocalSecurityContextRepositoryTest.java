/**
 * Archivo: LocalSecurityContextRepositoryTest.java. Modulo: certificados.
 * Pruebas de carga y contencion del contexto de seguridad desde la sesion local.
 */
package ec.edu.espe.sigi.certificates.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpRequestResponseHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocalSecurityContextRepositoryTest {

    @Mock
    private LocalAuthService authService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private HttpRequestResponseHolder holder(HttpSession session) {
        var request = mock(HttpServletRequest.class);
        var response = mock(HttpServletResponse.class);
        when(request.getSession(false)).thenReturn(session);
        return new HttpRequestResponseHolder(request, response);
    }

    @Test
    void loadContextWithoutSessionOrAttributeReturnsEmptyContext() {
        var repository = new LocalSecurityContextRepository(authService);
        assertNull(repository.loadContext(holder(null)).getAuthentication());

        var session = mock(HttpSession.class);
        when(session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenReturn(null);
        assertNull(repository.loadContext(holder(session)).getAuthentication());

        var other = mock(HttpSession.class);
        when(other.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenReturn(123);
        assertNull(repository.loadContext(holder(other)).getAuthentication());
    }

    @Test
    void loadContextHandlesExpiredSession() {
        var repository = new LocalSecurityContextRepository(authService);
        var session = mock(HttpSession.class);
        when(session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenThrow(new IllegalStateException("expired"));
        assertNull(repository.loadContext(holder(session)).getAuthentication());
    }

    @Test
    void loadContextInvalidatesSessionWhenAccountNoLongerExists() {
        var repository = new LocalSecurityContextRepository(authService);
        var session = mock(HttpSession.class);
        when(session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenReturn("admin");
        when(authService.findPrincipal("admin")).thenReturn(Optional.empty());
        assertNull(repository.loadContext(holder(session)).getAuthentication());
        verify(session).invalidate();

        var expired = mock(HttpSession.class);
        when(expired.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenReturn("admin");
        doThrow(new IllegalStateException("expired")).when(expired).invalidate();
        assertNull(repository.loadContext(holder(expired)).getAuthentication());
    }

    @Test
    void loadContextRestoresPrincipalAndAuthorities() {
        var principal = new LocalPrincipal("admin", 7606L, "Administrador", null,
                List.of("SUPERADMIN"), List.of("ADMIN_PANEL"), false);
        when(authService.findPrincipal("admin")).thenReturn(Optional.of(principal));
        var session = mock(HttpSession.class);
        when(session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenReturn("admin");
        var repository = new LocalSecurityContextRepository(authService);

        var context = repository.loadContext(holder(session));
        assertNotNull(context.getAuthentication());
        assertEquals(principal, context.getAuthentication().getPrincipal());
        var authorities = context.getAuthentication().getAuthorities().stream()
                .map(a -> a.getAuthority()).toList();
        assertTrue(authorities.contains("ADMIN_PANEL"));
        assertTrue(authorities.contains("ROLE_SUPERADMIN"));
    }

    @Test
    void saveIsNoOpAndContainsContextChecksSessionAttribute() {
        var repository = new LocalSecurityContextRepository(authService);
        var request = mock(HttpServletRequest.class);
        repository.saveContext(SecurityContextHolder.createEmptyContext(), request, mock(HttpServletResponse.class));
        verify(request, never()).getSession(org.mockito.ArgumentMatchers.anyBoolean());

        assertFalse(repository.containsContext(request));

        var session = mock(HttpSession.class);
        when(request.getSession(false)).thenReturn(session);
        assertFalse(repository.containsContext(request));
        when(session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenReturn("admin");
        assertTrue(repository.containsContext(request));
        when(session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE)).thenThrow(new IllegalStateException());
        assertFalse(repository.containsContext(request));
    }
}
