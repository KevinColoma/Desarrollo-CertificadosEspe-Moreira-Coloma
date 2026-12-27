/**
 * Archivo: AdminSignerControllerTest.java. Modulo: certificados.
 * Pruebas del endpoint de actualizacion del firmante y exigencia de sesion administrativa.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.service.administration.SignerService;
import ec.edu.espe.sigi.certificates.security.LocalPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminSignerControllerTest {

    @Mock
    private SignerService service;

    private AdminSignerController controller;
    private HttpServletRequest http;

    @BeforeEach
    void setUp() {
        controller = new AdminSignerController(service);
        http = mock(HttpServletRequest.class);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void loginAdmin() {
        var principal = new LocalPrincipal("admin", 7606L, "Administrador", null, List.of("SUPERADMIN"),
                List.of("ADMIN_PANEL"), false);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,
                null, List.of(new SimpleGrantedAuthority("ADMIN_PANEL"))));
    }

    @Test
    void updateDelegatesAuthenticatedActorAndAddress() {
        loginAdmin();
        when(http.getRemoteAddr()).thenReturn("10.0.0.1");
        var request = new SignerDTO.UpdateRequest(7602L, null, "Directora", LocalDate.of(2026, 1, 1),
                null, null, null, false);
        var summary = new SignerDTO.Summary(7L, 7602L, "Patricia", "Directora", LocalDate.of(2026, 1, 1),
                null, "ACTIVO", "image/png", 10L, null, null);
        when(service.update(7L, request, "admin", "10.0.0.1")).thenReturn(summary);

        assertSame(summary, controller.update(7L, request, http));
        verify(service).update(7L, request, "admin", "10.0.0.1");
    }

    @Test
    void createReturnsCreatedResponse() {
        loginAdmin();
        when(http.getRemoteAddr()).thenReturn("127.0.0.1");
        var request = new SignerDTO.CreateRequest(7602L, null, "Directora", LocalDate.of(2026, 1, 1),
                "image/png", "AAA", null);
        var summary = new SignerDTO.Summary(8L, 7602L, "Patricia", "Directora", LocalDate.of(2026, 1, 1),
                null, "ACTIVO", "image/png", 10L, null, null);
        when(service.create(request, "admin", "127.0.0.1")).thenReturn(summary);

        var response = controller.create(request, http);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertSame(summary, response.getBody());
    }

    @Test
    void mutationsRequireAnAuthenticatedSession() {
        var update = new SignerDTO.UpdateRequest(null, null, null, null, null, null, null, false);
        var create = new SignerDTO.CreateRequest(null, null, null, null, null, null, null);
        assertThrows(AccessDeniedException.class, () -> controller.update(7L, update, http));
        assertThrows(AccessDeniedException.class, () -> controller.create(create, http));
        verifyNoInteractions(service);
    }
}
