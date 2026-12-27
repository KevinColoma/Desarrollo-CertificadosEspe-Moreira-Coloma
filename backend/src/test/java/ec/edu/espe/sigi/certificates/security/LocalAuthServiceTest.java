/**
 * Archivo: LocalAuthServiceTest.java. Modulo: certificados.
 * Pruebas unitarias de autenticacion local: BCrypt, bloqueo por intentos, cambio obligatorio y politica de clave.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import ec.edu.espe.sigi.certificates.core.service.admin.AuditService;
import ec.edu.espe.sigi.certificates.core.service.admin.ParameterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LocalAuthServiceTest {

    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    @Mock
    private UserAccountRepository accounts;
    @Mock
    private ParameterService parameters;
    @Mock
    private AuditService audit;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private LocalAuthService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new LocalAuthService(accounts, encoder, parameters, audit, clock, 3, 10, 8);
    }

    private void stubLimits() {
        lenient().when(parameters.intValue("SEGURIDAD_MAX_INTENTOS", 3)).thenReturn(3);
        lenient().when(parameters.intValue("SEGURIDAD_BLOQUEO_MINUTOS", 10)).thenReturn(10);
        lenient().when(parameters.intValue("SEGURIDAD_LONGITUD_MINIMA_CLAVE", 8)).thenReturn(8);
    }

    private UserAccount account(String password, String status, int failed, LocalDateTime locked) {
        return new UserAccount(10L, 7101L, "carlos.andrade", "Carlos Alberto Andrade Vega",
                "carlos.andrade@espe.edu.ec", encoder.encode(password), status, false, failed, locked,
                List.of("DOCENTE"), List.of("VIEW_OWN_CONTEXT", "VIEW_OWN_PARTICIPATIONS"));
    }

    @Test
    void authenticatesWithValidCredentialsAndResetsFailures() {
        stubLimits();
        var account = account("Demo123*", UserAccount.STATUS_ACTIVE, 0, null);
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account));

        var principal = service.authenticate(" Carlos.Andrade ", "Demo123*", "127.0.0.1");

        assertEquals("carlos.andrade", principal.username());
        assertEquals(7101L, principal.personId());
        assertEquals("Carlos Alberto Andrade Vega", principal.displayName());
        assertEquals(List.of("DOCENTE"), principal.roles());
        assertTrue(principal.hasPermission("VIEW_OWN_PARTICIPATIONS"));
        verify(accounts).updateLoginSuccess(eq(10L), any(LocalDateTime.class));
        verify(audit).writeEvent(eq("carlos.andrade"), eq(7101L), eq("LOGIN_OK"), eq("USUARIO"),
                eq("10"), anyString(), eq("127.0.0.1"));
    }

    @Test
    void rejectsWrongPasswordAndReportsRemainingAttempts() {
        stubLimits();
        var account = account("Demo123*", UserAccount.STATUS_ACTIVE, 0, null);
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account));

        var failure = assertThrows(AuthFailureException.class,
                () -> service.authenticate("carlos.andrade", "mala", "127.0.0.1"));

        assertEquals(HttpStatus.UNAUTHORIZED, failure.status());
        assertTrue(failure.getMessage().contains("Intentos restantes: 2"));
        verify(accounts).updateLoginFailure(10L, 1, null);
        verify(accounts, never()).updateLoginSuccess(anyLong(), any());
    }

    @Test
    void locksAccountWhenMaximumAttemptsAreReached() {
        stubLimits();
        var account = account("Demo123*", UserAccount.STATUS_ACTIVE, 2, null);
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account));

        var failure = assertThrows(AuthFailureException.class,
                () -> service.authenticate("carlos.andrade", "mala", "127.0.0.1"));

        assertEquals(HttpStatus.LOCKED, failure.status());
        var lockedUntil = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(accounts).updateLoginFailure(eq(10L), eq(3), lockedUntil.capture());
        assertEquals(LocalDateTime.ofInstant(NOW.plusSeconds(600), ZONE), lockedUntil.getValue());
    }

    @Test
    void rejectsAccountWhileItIsStillLocked() {
        var account = account("Demo123*", UserAccount.STATUS_ACTIVE, 3,
                LocalDateTime.ofInstant(NOW.plusSeconds(120), ZONE));
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account));

        var failure = assertThrows(AuthFailureException.class,
                () -> service.authenticate("carlos.andrade", "Demo123*", "127.0.0.1"));

        assertEquals(HttpStatus.LOCKED, failure.status());
        assertTrue(failure.getMessage().contains("bloqueada temporalmente"));
        verify(accounts, never()).updateLoginFailure(anyLong(), anyInt(), any());
    }

    @Test
    void rejectsInactiveAccountBeforePasswordCheck() {
        var account = account("Demo123*", UserAccount.STATUS_INACTIVE, 0, null);
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account));

        var failure = assertThrows(AuthFailureException.class,
                () -> service.authenticate("carlos.andrade", "Demo123*", "127.0.0.1"));

        assertEquals(HttpStatus.FORBIDDEN, failure.status());
        verify(accounts, never()).updateLoginSuccess(anyLong(), any());
    }

    @Test
    void changePasswordValidatesCurrentPasswordAndUpdatesHash() {
        stubLimits();
        var account = account("Demo123*", UserAccount.STATUS_ACTIVE, 0, null);
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account));

        assertThrows(BusinessException.class,
                () -> service.changePassword("carlos.andrade", "incorrecta", "Nueva2026*", "127.0.0.1"));

        service.changePassword("carlos.andrade", "Demo123*", "Nueva2026*", "127.0.0.1");

        var hash = ArgumentCaptor.forClass(String.class);
        verify(accounts).updatePassword(eq(10L), hash.capture(), eq(false));
        assertTrue(encoder.matches("Nueva2026*", hash.getValue()));
        verify(audit).writeEvent(eq("carlos.andrade"), eq(7101L), eq("CLAVE_ACTUALIZADA"), eq("USUARIO"),
                eq("10"), anyString(), eq("127.0.0.1"));
    }

    @Test
    void passwordPolicyRejectsWeakPasswords() {
        stubLimits();
        assertThrows(BusinessException.class, () -> service.validateNewPassword("Corta1", "carlos.andrade"));
        assertThrows(BusinessException.class, () -> service.validateNewPassword("SinNumeros", "carlos.andrade"));
        assertThrows(BusinessException.class, () -> service.validateNewPassword("12345678", "carlos.andrade"));
        assertThrows(BusinessException.class, () -> service.validateNewPassword("Carlos.Andrade2026", "carlos.andrade"));
        assertThrows(BusinessException.class, () -> service.validateNewPassword("Clave 2026", "carlos.andrade"));
        assertDoesNotThrow(() -> service.validateNewPassword("Gestion2026*", "carlos.andrade"));
    }

    @Test
    void rejectsBlankCredentialsAndUnknownUser() {
        assertThrows(AuthFailureException.class, () -> service.authenticate(null, "x", "127.0.0.1"));
        assertThrows(AuthFailureException.class, () -> service.authenticate("carlos.andrade", " ", "127.0.0.1"));
        when(accounts.findByUsername("nadie")).thenReturn(Optional.empty());
        var failure = assertThrows(AuthFailureException.class,
                () -> service.authenticate("nadie", "x", "127.0.0.1"));
        assertEquals(HttpStatus.UNAUTHORIZED, failure.status());
        verify(audit).writeEvent("nadie", null, "LOGIN_FALLIDO", "USUARIO", null, "Usuario inexistente", "127.0.0.1");
    }

    @Test
    void findPrincipalFiltersBlankInactiveAndLockedAccounts() {
        assertTrue(service.findPrincipal(null).isEmpty());
        assertTrue(service.findPrincipal("  ").isEmpty());
        when(accounts.findByUsername("carlos.andrade")).thenReturn(
                Optional.of(account("Demo123*", UserAccount.STATUS_ACTIVE, 0, null)));
        assertTrue(service.findPrincipal(" Carlos.Andrade ").isPresent());
        when(accounts.findByUsername("carlos.andrade")).thenReturn(
                Optional.of(account("Demo123*", UserAccount.STATUS_INACTIVE, 0, null)));
        assertTrue(service.findPrincipal("carlos.andrade").isEmpty());
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account("Demo123*",
                UserAccount.STATUS_ACTIVE, 3, LocalDateTime.ofInstant(NOW.plusSeconds(60), ZONE))));
        assertTrue(service.findPrincipal("carlos.andrade").isEmpty());
    }

    @Test
    void changePasswordRejectsUnknownInactiveLockedAndRepeatedPassword() {
        when(accounts.findByUsername("nadie")).thenReturn(Optional.empty());
        assertThrows(AuthFailureException.class,
                () -> service.changePassword("nadie", "x", "Nueva2026*", "127.0.0.1"));
        when(accounts.findByUsername("carlos.andrade")).thenReturn(
                Optional.of(account("Demo123*", UserAccount.STATUS_INACTIVE, 0, null)));
        assertThrows(AuthFailureException.class,
                () -> service.changePassword("carlos.andrade", "Demo123*", "Nueva2026*", "127.0.0.1"));
        when(accounts.findByUsername("carlos.andrade")).thenReturn(Optional.of(account("Demo123*",
                UserAccount.STATUS_ACTIVE, 3, LocalDateTime.ofInstant(NOW.plusSeconds(60), ZONE))));
        assertThrows(AuthFailureException.class,
                () -> service.changePassword("carlos.andrade", "Demo123*", "Nueva2026*", "127.0.0.1"));
        stubLimits();
        when(accounts.findByUsername("carlos.andrade")).thenReturn(
                Optional.of(account("Demo123*", UserAccount.STATUS_ACTIVE, 0, null)));
        assertThrows(BusinessException.class,
                () -> service.changePassword("carlos.andrade", "Demo123*", "Demo123*", "127.0.0.1"));
    }

}
