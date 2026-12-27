/**
 * Archivo: JdbcNotificationRepositoryTest.java. Modulo: certificados.
 * Pruebas unitarias de sentencias JDBC, mapeo e idempotencia de notificaciones (sin base de datos).
 */
package ec.edu.espe.sigi.certificates.core.repository.notifications;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcNotificationRepositoryTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 6, 1, 10, 0);

    @Mock
    private JdbcTemplate jdbc;
    private JdbcNotificationRepository repository;

    @BeforeEach
    void setUp() {
        repository = new JdbcNotificationRepository(jdbc);
    }

    @Test
    void insertsNotificationWithAllColumnsAndHandlesNullReferences() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        when(connection.prepareStatement(anyString())).thenReturn(ps);
        when(jdbc.update(any(PreparedStatementCreator.class))).thenReturn(1);

        assertTrue(repository.insert(7101L, "CASE_ASSIGNED", "Caso asignado", "Mensaje", null, null,
                "CASO_ADMINISTRATIVO", "12", "/certificados/casos/12", "CASE_ASSIGNED:12", CREATED_AT));

        ArgumentCaptor<PreparedStatementCreator> creator = ArgumentCaptor.forClass(PreparedStatementCreator.class);
        verify(jdbc).update(creator.capture());
        creator.getValue().createPreparedStatement(connection);
        verify(ps).setLong(1, 7101L);
        verify(ps).setString(2, "CASE_ASSIGNED");
        verify(ps).setString(3, "Caso asignado");
        verify(ps).setString(4, "Mensaje");
        verify(ps).setNull(5, Types.NUMERIC);
        verify(ps).setNull(6, Types.NUMERIC);
        verify(ps).setString(7, "CASO_ADMINISTRATIVO");
        verify(ps).setString(8, "12");
        verify(ps).setString(9, "/certificados/casos/12");
        verify(ps).setString(10, "CASE_ASSIGNED:12");
        verify(ps).setTimestamp(11, Timestamp.valueOf(CREATED_AT));
        verify(ps).setLong(12, 7101L);
        verify(ps).setString(13, "CASE_ASSIGNED:12");
    }

    @Test
    void duplicateConcurrentInsertIsAnIdempotentNoOp() {
        when(jdbc.update(any(PreparedStatementCreator.class)))
                .thenThrow(new DuplicateKeyException("ORA-00001 UQ_NOTIFICACION_CLAVE"));

        assertFalse(repository.insert(7101L, "CASE_ASSIGNED", "Caso asignado", "Mensaje", 12L, null,
                "CASO_ADMINISTRATIVO", "12", "/certificados/casos/12", "CASE_ASSIGNED:12", CREATED_AT));
        assertFalse(repository.insert(7101L, "CASE_ASSIGNED", "Caso asignado", "Mensaje", 12L, 9101L,
                "SOLICITUD", "9101", "/certificados/casos/12", "OBSERVED:9101:1", CREATED_AT));
    }

    @Test
    void findsRecipientsByPermissionExcludingTheActor() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id_persona")).thenReturn(7602L);
        when(rs.getString("full_name")).thenReturn("Directora Prueba");
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            RowMapper<NotificationRepository.Recipient> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        });

        var recipients = repository.recipientsByPermission("ASSIGN_EXTERNAL_CASE", 7601L);

        assertEquals(List.of(new NotificationRepository.Recipient(7602L, "Directora Prueba")), recipients);
        verify(jdbc).query(anyString(), any(RowMapper.class), eq("ASSIGN_EXTERNAL_CASE"), eq(7601L));
    }

    @Test
    void mapsInboxRowsWithNullableReferencesAndReadFlag() throws Exception {
        ResultSet pending = mock(ResultSet.class);
        when(pending.getLong("id_caso")).thenReturn(0L);
        when(pending.getLong("id_solicitud")).thenReturn(0L);
        when(pending.wasNull()).thenReturn(true, true);
        when(pending.getTimestamp("fecha_lectura")).thenReturn(null);
        when(pending.getLong("id_notificacion")).thenReturn(4L);
        when(pending.getString("codigo")).thenReturn("CASE_ASSIGNED");
        when(pending.getString("titulo")).thenReturn("Caso asignado");
        when(pending.getString("mensaje")).thenReturn("Mensaje");
        when(pending.getString("ruta")).thenReturn("/certificados/casos/12");
        when(pending.getTimestamp("fecha_creacion")).thenReturn(Timestamp.valueOf(CREATED_AT));

        ResultSet read = mock(ResultSet.class);
        when(read.getLong("id_caso")).thenReturn(12L);
        when(read.getLong("id_solicitud")).thenReturn(9101L);
        when(read.getTimestamp("fecha_lectura")).thenReturn(Timestamp.valueOf(CREATED_AT));
        when(read.getLong("id_notificacion")).thenReturn(5L);
        when(read.getString("codigo")).thenReturn("REQUEST_OBSERVED");
        when(read.getString("titulo")).thenReturn("Solicitud observada");
        when(read.getString("mensaje")).thenReturn("Detalle");
        when(read.getString("ruta")).thenReturn("/certificados/casos/12");
        when(read.getTimestamp("fecha_creacion")).thenReturn(Timestamp.valueOf(CREATED_AT));

        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            RowMapper<NotificationRepository.Row> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(pending, 0), mapper.mapRow(read, 1));
        });

        var rows = repository.findInbox(7101L);
        verify(jdbc).query(anyString(), any(RowMapper.class), eq(7101L));

        assertEquals(2, rows.size());
        NotificationRepository.Row first = rows.get(0);
        assertEquals(4L, first.id());
        assertEquals("CASE_ASSIGNED", first.code());
        assertNull(first.caseId());
        assertNull(first.requestId());
        assertFalse(first.read());
        assertEquals(CREATED_AT, first.createdAt());
        NotificationRepository.Row second = rows.get(1);
        assertEquals(12L, second.caseId());
        assertEquals(9101L, second.requestId());
        assertTrue(second.read());
    }

    @Test
    void countsAllAndUnreadNotifications() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(120L, 3L);
        assertEquals(120L, repository.countAll(7101L));
        assertEquals(3L, repository.countUnread(7101L));

        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn((Long) null);
        assertEquals(0L, repository.countAll(7101L));
        assertEquals(0L, repository.countUnread(7101L));
    }

    @Test
    void marksOneOrAllNotificationsAsRead() {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1, 0, 2);
        assertTrue(repository.markRead(7101L, 4L));
        assertFalse(repository.markRead(7101L, 99L));
        assertEquals(2, repository.markAllRead(7101L));
        verify(jdbc, org.mockito.Mockito.times(3)).update(anyString(), any(Object[].class));
    }
}
