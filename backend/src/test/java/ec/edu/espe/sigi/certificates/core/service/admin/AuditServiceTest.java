/**
 * Archivo: AuditServiceTest.java. Modulo: certificados.
 * Pruebas de registro, truncado, tolerancia a fallos y busqueda paginada de auditoria.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AuditDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.admin.AuditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

    @Mock
    private AuditRepository repository;

    private Clock clock;
    private AuditService service;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-12-26T15:00:00Z"), ZoneOffset.UTC);
        service = new AuditService(repository, clock);
    }

    @Test
    void recordTruncatesFieldsAndToleratesFailures() {
        long personId = 7606L;
        service.writeEvent("u".repeat(70), personId, "a".repeat(90), "e".repeat(70), "i".repeat(110),
                "d".repeat(1200), "p".repeat(50));

        verify(repository).insert(eq(LocalDateTime.now(clock.withZone(ZONE))), eq("u".repeat(60)), eq(personId),
                eq("a".repeat(80)), eq("e".repeat(60)), eq("i".repeat(100)), eq("d".repeat(1000)),
                eq("p".repeat(45)));

        doThrow(new RuntimeException("db down")).when(repository).insert(any(), any(), any(), any(), any(), any(),
                any(), any());
        service.writeEvent("admin", null, "LOGIN", "USUARIO", null, null, "127.0.0.1");
    }

    @Test
    void searchClampsPageAndSizeAndValidatesDates() {
        var entry = new AuditDTO.Entry(1L, LocalDateTime.of(2026, 12, 26, 10, 0), "admin", null,
                "LOGIN_OK", "USUARIO", null, "Inicio", "127.0.0.1");
        when(repository.count("LOGIN", "admin", null, null)).thenReturn(25L);
        when(repository.search("LOGIN", "admin", null, null, 0, 20)).thenReturn(List.of(entry));

        var page = service.search("LOGIN", "admin", 0, 20);
        assertEquals(1, page.items().size());
        assertEquals(2L, page.totalPages());
        assertEquals(25L, page.totalElements());

        when(repository.count(any(), any(), any(), any())).thenReturn(1L);
        when(repository.search(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(List.of(entry));
        var clamped = service.search(null, null, -5, 500);
        assertEquals(0, clamped.page());
        assertEquals(100, clamped.size());
        verify(repository).search(isNull(), isNull(), isNull(), isNull(), eq(0), eq(100));

        LocalDate from = LocalDate.of(2026, 12, 27);
        LocalDate to = LocalDate.of(2026, 12, 26);
        assertThrows(BusinessException.class, () -> service.search(null, null, from, to, 0, 20));

        when(repository.count(null, null, to, from)).thenReturn(0L);
        when(repository.search(null, null, to, from, 0, 20)).thenReturn(List.of());
        var empty = service.search(null, null, to, from, 0, 20);
        assertEquals(0, empty.totalElements());
        assertEquals(0L, empty.totalPages());
    }
}
