/**
 * Archivo: JdbcDirectorDemoRepositoryTest.java. Modulo: certificados.
 * Verifica que el conteo de firmas pendientes reutilice el filtro de la consulta paginada.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.PendingFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcDirectorDemoRepositoryTest {

    @Mock
    private JdbcTemplate jdbc;
    private JdbcDirectorDemoRepository repository;

    @BeforeEach
    void setUp() {
        repository = new JdbcDirectorDemoRepository(jdbc,
                Clock.fixed(Instant.parse("2026-06-01T15:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void pendingCountWithFilterBindsTheSameConditionsAsTheListQuery() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(4L);
        var filter = new PendingFilter("Demo", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

        assertEquals(4L, repository.pendingCount(filter));

        var sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), any(Object[].class));
        assertTrue(sql.getValue().startsWith("SELECT COUNT(*)"));
        assertTrue(sql.getValue().contains("r.fecha_revision >= ?"));
        assertTrue(sql.getValue().contains("r.fecha_revision < ?"));
        assertTrue(sql.getValue().contains("LIKE ? ESCAPE"));
    }

    @Test
    void pendingCountWithoutFilterDoesNotBindFilterConditions() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(2L);

        assertEquals(2L, repository.pendingCount());
        clearInvocations(jdbc);
        assertEquals(2L, repository.pendingCount(null));

        var sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), any(Object[].class));
        assertFalse(sql.getValue().contains("fecha_revision >="));
        assertFalse(sql.getValue().contains("LIKE ? ESCAPE"));
    }
}
