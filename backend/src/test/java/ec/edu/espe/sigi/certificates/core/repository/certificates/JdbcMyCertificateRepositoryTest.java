/**
 * Archivo: JdbcMyCertificateRepositoryTest.java. Modulo: certificados.
 * Pruebas unitarias del mapeo, filtros y paginacion del historial propio (sin base de datos).
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.MyCertificateDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcMyCertificateRepositoryTest {

    private static final Timestamp ISSUED_AT = Timestamp.valueOf("2026-06-01 10:00:00");

    @Mock
    private JdbcTemplate jdbc;
    private JdbcMyCertificateRepository repository;

    @BeforeEach
    void setUp() {
        repository = new JdbcMyCertificateRepository(jdbc);
    }

    @Test
    void mapsIndividualAndGroupedCertificatesForTheOwner() throws Exception {
        ResultSet individual = mock(ResultSet.class);
        when(individual.getString("kind")).thenReturn("INDIVIDUAL");
        when(individual.getLong("ref_id")).thenReturn(9L);
        when(individual.getString("identifier")).thenReturn("CERT-2026-9");
        when(individual.getTimestamp("issued_at")).thenReturn(ISSUED_AT);
        when(individual.getLong("participation_id")).thenReturn(8101L);
        when(individual.getLong("request_id")).thenReturn(9101L);
        when(individual.getLong("item_count")).thenReturn(0L);
        when(individual.wasNull()).thenReturn(false, false, true);

        ResultSet grouped = mock(ResultSet.class);
        when(grouped.getString("kind")).thenReturn("GRUPAL");
        when(grouped.getLong("ref_id")).thenReturn(4L);
        when(grouped.getString("identifier")).thenReturn("CERT-GRUPAL-4");
        when(grouped.getTimestamp("issued_at")).thenReturn(ISSUED_AT);
        when(grouped.getLong("participation_id")).thenReturn(0L);
        when(grouped.getLong("request_id")).thenReturn(0L);
        when(grouped.getLong("item_count")).thenReturn(2L);
        when(grouped.wasNull()).thenReturn(true, true, false);

        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            RowMapper<MyCertificateDTO.Item> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(individual, 0), mapper.mapRow(grouped, 1));
        });

        var search = new MyCertificateRepository.Search(MyCertificateDTO.Kind.INDIVIDUAL, "cert", 2026, 1, 10);
        List<MyCertificateDTO.Item> items = repository.findByOwner(7101L, search);
        verify(jdbc).query(anyString(), any(RowMapper.class),
                eq(7101L), eq(7101L), eq("INDIVIDUAL"), eq("%cert%"), eq("%cert%"), eq("2026"), eq(10L), eq(10));

        assertEquals(2, items.size());
        MyCertificateDTO.Item first = items.get(0);
        assertEquals(MyCertificateDTO.Kind.INDIVIDUAL, first.kind());
        assertEquals(9L, first.id());
        assertEquals("CERT-2026-9", first.identifier());
        assertEquals(LocalDateTime.of(2026, 6, 1, 10, 0), first.issuedAt());
        assertEquals(8101L, first.participationId());
        assertEquals(9101L, first.requestId());
        assertNull(first.itemCount());
        MyCertificateDTO.Item second = items.get(1);
        assertEquals(MyCertificateDTO.Kind.GRUPAL, second.kind());
        assertEquals(4L, second.id());
        assertNull(second.participationId());
        assertNull(second.requestId());
        assertEquals(2L, second.itemCount());
    }

    @Test
    void countsFilteredCertificatesForTheOwner() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(7L, (Long) null);
        var search = new MyCertificateRepository.Search(MyCertificateDTO.Kind.GRUPAL, null, null, 0, 10);
        assertEquals(7L, repository.countByOwner(7101L, search));
        var empty = new MyCertificateRepository.Search(null, null, null, 0, 10);
        assertEquals(0L, repository.countByOwner(7101L, empty));
    }
}
