/**
 * Archivo: JdbcAdministrativeCaseRepositoryFilterTest.java. Modulo: certificados.
 * Verifica que el SQL combine el alcance del analista con los filtros opcionales.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.CaseFilter;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcAdministrativeCaseRepositoryFilterTest {

    @Mock
    private JdbcTemplate jdbc;

    @Test
    void analystScopeAndAnalystFilterAreBothBound() {
        JdbcAdministrativeCaseRepository repository = new JdbcAdministrativeCaseRepository(jdbc);
        var scope = new Scope(7603L, false);
        var filter = new CaseFilter("Demo", "EN_REVISION", 7604L, LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31));
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.count(scope, filter);
        repository.list(scope, 1, 10, filter);

        var countSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(countSql.capture(), eq(Long.class), any(Object[].class));
        assertTrue(countSql.getValue().contains("c.id_analista = ?"));
        assertTrue(countSql.getValue().contains("c.estado = ?"));
        assertTrue(countSql.getValue().contains("LIKE ? ESCAPE"));
        assertEquals(2, occurrences(countSql.getValue(), "c.id_analista = ?"));

        var listSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(listSql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(listSql.getValue().contains("ORDER BY c.fecha_recepcion DESC, c.id_caso DESC"));
        assertTrue(listSql.getValue().contains("OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"));
        assertEquals(2, occurrences(listSql.getValue(), "c.id_analista = ?"));
    }

    private static int occurrences(String text, String token) {
        int count = 0;
        int from = 0;
        while ((from = text.indexOf(token, from)) >= 0) {
            count++;
            from += token.length();
        }
        return count;
    }
}
