/**
 * Archivo: SignerRepositoryTest.java. Modulo: certificados.
 * Pruebas unitarias de mapeo y sentencias JDBC del firmante (sin base de datos).
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.io.ByteArrayInputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SignerRepositoryTest {

    @Mock
    private JdbcTemplate jdbc;
    private SignerRepository repository;

    @BeforeEach
    void setUp() {
        repository = new SignerRepository(jdbc);
    }

    @Test
    void findByIdMapsSignerAndElectronicSignatureMetadata() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id_director_firmante")).thenReturn(7L);
        when(rs.getLong("id_persona")).thenReturn(7602L);
        when(rs.getString("person_name")).thenReturn("Patricia Cevallos");
        when(rs.getString("cargo")).thenReturn("Directora");
        when(rs.getDate("fecha_inicio_vigencia")).thenReturn(java.sql.Date.valueOf("2026-01-01"));
        when(rs.getDate("fecha_fin_vigencia")).thenReturn(null);
        when(rs.getString("estado")).thenReturn("ACTIVO");
        when(rs.getString("tipo_archivo")).thenReturn("image/png");
        when(rs.getLong("image_bytes")).thenReturn(1200L);
        when(rs.getTimestamp("fecha_registro")).thenReturn(Timestamp.valueOf("2026-01-01 09:00:00"));
        when(rs.getString("p12_huella_sha256")).thenReturn("F".repeat(64));
        when(rs.getString("p12_alias")).thenReturn("firmante");
        when(rs.getString("p12_titular")).thenReturn("Directora Prueba");
        when(rs.getString("p12_emisor")).thenReturn("BCE");
        when(rs.getString("p12_numero_serie")).thenReturn("AB12");
        when(rs.getDate("p12_valido_desde")).thenReturn(java.sql.Date.valueOf("2026-01-01"));
        when(rs.getDate("p12_valido_hasta")).thenReturn(java.sql.Date.valueOf("2027-01-01"));
        when(rs.getTimestamp("p12_registrado_en")).thenReturn(Timestamp.valueOf("2026-02-01 10:00:00"));

        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            RowMapper<SignerDTO.Summary> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        });

        SignerDTO.Summary summary = repository.findById(7L).orElseThrow();
        assertEquals(7L, summary.id());
        assertEquals(7602L, summary.personId());
        assertEquals(LocalDate.of(2026, 1, 1), summary.startDate());
        assertEquals(1200L, summary.imageBytes());
        assertNotNull(summary.electronicSignature());
        assertEquals("Directora Prueba", summary.electronicSignature().holder());
        assertEquals(LocalDate.of(2027, 1, 1), summary.electronicSignature().validTo());
        assertEquals(LocalDateTime.of(2026, 2, 1, 10, 0), summary.electronicSignature().registeredAt());
    }

    @Test
    void findByIdWithoutElectronicSignatureReturnsNullMetadata() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id_director_firmante")).thenReturn(7L);
        when(rs.getLong("id_persona")).thenReturn(7602L);
        when(rs.getDate("fecha_inicio_vigencia")).thenReturn(java.sql.Date.valueOf("2026-01-01"));
        when(rs.getTimestamp("fecha_registro")).thenReturn(Timestamp.valueOf("2026-01-01 09:00:00"));
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            RowMapper<SignerDTO.Summary> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        });

        SignerDTO.Summary summary = repository.findById(7L).orElseThrow();
        assertEquals(null, summary.electronicSignature());
    }

    @Test
    void findsEncryptedP12ByDocumentSignerId() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(new SignerRepository.EncryptedP12(new byte[]{1}, new byte[]{2})));
        Optional<SignerRepository.EncryptedP12> stored = repository.findEncryptedP12BySignerId(55L);
        assertTrue(stored.isPresent());
        assertEquals(1, stored.get().archive().length);
        verify(jdbc).query(anyString(), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void readsLatestEndDateAndPersonUniqueness() {
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class)))
                .thenReturn(LocalDate.of(2025, 12, 31));
        assertEquals(LocalDate.of(2025, 12, 31), repository.latestEndDateExcluding(7L));

        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(1L);
        assertTrue(repository.identificationExists("1712345678", 0));
        assertTrue(repository.teacherIdExists("T-1", 0));
        assertTrue(repository.personExists(7602L));
    }

    @Test
    void insertsSignerWithGeneratedKey() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        when(connection.prepareStatement(anyString(), any(String[].class))).thenReturn(ps);
        when(jdbc.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            PreparedStatementCreator creator = invocation.getArgument(0);
            KeyHolder keys = invocation.getArgument(1);
            creator.createPreparedStatement(connection);
            ((GeneratedKeyHolder) keys).getKeyList().add(Map.of("ID_DIRECTOR_FIRMANTE", 42L));
            return 1;
        });

        long id = repository.insert(7602L, "Directora", LocalDate.of(2026, 1, 1), "image/png", new byte[]{1, 2});
        assertEquals(42L, id);
        verify(ps).setLong(1, 7602L);
        verify(ps).setString(2, "Directora");
        verify(ps).setBinaryStream(eq(3), any(ByteArrayInputStream.class), eq(2));
        verify(ps).setString(4, "image/png");
        verify(ps).setDate(5, java.sql.Date.valueOf("2026-01-01"));
    }

    @Test
    void insertsPersonWithGeneratedKey() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        when(connection.prepareStatement(anyString(), any(String[].class))).thenReturn(ps);
        when(jdbc.update(any(PreparedStatementCreator.class), any(KeyHolder.class))).thenAnswer(invocation -> {
            PreparedStatementCreator creator = invocation.getArgument(0);
            KeyHolder keys = invocation.getArgument(1);
            creator.createPreparedStatement(connection);
            ((GeneratedKeyHolder) keys).getKeyList().add(Map.of("ID_PERSONA", 9001L));
            return 1;
        });

        long id = repository.insertPerson(new SignerDTO.NewPerson("1712345678", "T-1", "Ana", "Pérez",
                "ana@espe.edu.ec", "UGI"));
        assertEquals(9001L, id);
        verify(ps).setString(1, "1712345678");
        verify(ps).setString(2, "T-1");
        verify(ps).setString(3, "Ana");
        verify(ps).setString(4, "Pérez");
        verify(ps).setString(5, "ana@espe.edu.ec");
        verify(ps).setString(6, "UGI");
    }

    @Test
    void updatesP12ColumnsAndClearsThem() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        when(connection.prepareStatement(anyString())).thenReturn(ps);
        when(jdbc.update(any(PreparedStatementCreator.class))).thenReturn(1);
        var data = new SignerRepository.P12Data(new byte[]{1}, new byte[]{2}, "firmante", "Directora",
                "BCE", "AB12", "F".repeat(64), LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1),
                LocalDateTime.of(2026, 6, 1, 9, 0));

        assertEquals(1, repository.updateP12(7L, data));
        ArgumentCaptor<PreparedStatementCreator> creator = ArgumentCaptor.forClass(PreparedStatementCreator.class);
        verify(jdbc).update(creator.capture());
        creator.getValue().createPreparedStatement(connection);
        verify(ps).setString(3, "firmante");
        verify(ps).setString(4, "Directora");
        verify(ps).setString(7, "F".repeat(64));
        verify(ps).setLong(11, 7L);
        verify(ps).setTimestamp(10, Timestamp.valueOf("2026-06-01 09:00:00"));

        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        assertEquals(1, repository.clearP12(7L));
    }
}
