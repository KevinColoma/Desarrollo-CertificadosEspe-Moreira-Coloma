/**
 * Archivo: JdbcNotificationRepository.java. Modulo: certificados.
 * Persistencia JDBC de notificaciones personales en CERTIFICADOS.NOTIFICACION.
 */
package ec.edu.espe.sigi.certificates.core.repository.notifications;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class JdbcNotificationRepository implements NotificationRepository {

    private static final String INSERT_SQL = """
            INSERT INTO CERTIFICADOS.NOTIFICACION
                (id_persona, codigo, titulo, mensaje, id_caso, id_solicitud, entidad, entidad_id, ruta,
                 clave_idempotencia, fecha_creacion)
            SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ? FROM DUAL
            WHERE NOT EXISTS (SELECT 1 FROM CERTIFICADOS.NOTIFICACION n
                              WHERE n.id_persona = ? AND n.clave_idempotencia = ?)
            """;

    private final JdbcTemplate jdbc;

    @Autowired
    public JdbcNotificationRepository(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    JdbcNotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Recipient> recipientsByPermission(String permissionCode, long excludePersonId) {
        return jdbc.query("""
                SELECT DISTINCT u.id_persona, p.nombres || ' ' || p.apellidos AS full_name
                FROM CERTIFICADOS.USUARIO u
                JOIN CERTIFICADOS.PERSONA p ON p.id_persona = u.id_persona
                JOIN CERTIFICADOS.PERSONA_ROL pr ON pr.id_persona = u.id_persona
                JOIN CERTIFICADOS.ROL_PERMISO rp ON rp.id_rol = pr.id_rol
                JOIN CERTIFICADOS.PERMISO pm ON pm.id_permiso = rp.id_permiso
                WHERE u.estado = 'ACTIVO' AND pm.codigo = ? AND u.id_persona <> ?
                ORDER BY full_name
                """, (rs, row) -> new Recipient(rs.getLong("id_persona"), rs.getString("full_name")),
                permissionCode, excludePersonId);
    }

    @Override
    public boolean insert(long personId, String code, String title, String message, Long caseId, Long requestId,
                          String entity, String entityId, String route, String idempotencyKey,
                          LocalDateTime createdAt) {
        try {
            return jdbc.update(connection -> {
                var ps = connection.prepareStatement(INSERT_SQL);
                ps.setLong(1, personId);
                ps.setString(2, code);
                ps.setString(3, title);
                ps.setString(4, message);
                setNullableLong(ps, 5, caseId);
                setNullableLong(ps, 6, requestId);
                ps.setString(7, entity);
                ps.setString(8, entityId);
                ps.setString(9, route);
                ps.setString(10, idempotencyKey);
                ps.setTimestamp(11, Timestamp.valueOf(createdAt));
                ps.setLong(12, personId);
                ps.setString(13, idempotencyKey);
                return ps;
            }) > 0;
        } catch (DataIntegrityViolationException duplicate) {
            // Otro hilo insertó la misma clave entre el NOT EXISTS y el INSERT: la clave única
            // garantiza la idempotencia y el reintento debe comportarse como no-op.
            return false;
        }
    }

    @Override
    public List<Row> findInbox(long personId) {
        return jdbc.query("""
                SELECT id_notificacion, codigo, titulo, mensaje, ruta, id_caso, id_solicitud,
                       fecha_creacion, fecha_lectura
                FROM CERTIFICADOS.NOTIFICACION
                WHERE id_persona = ?
                ORDER BY CASE WHEN fecha_lectura IS NULL THEN 0 ELSE 1 END,
                         fecha_creacion DESC, id_notificacion DESC
                FETCH FIRST 100 ROWS ONLY
                """, (rs, row) -> mapRow(rs), personId);
    }

    @Override
    public long countAll(long personId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.NOTIFICACION
                WHERE id_persona = ?
                """, Long.class, personId);
        return count == null ? 0 : count;
    }

    @Override
    public long countUnread(long personId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.NOTIFICACION
                WHERE id_persona = ? AND fecha_lectura IS NULL
                """, Long.class, personId);
        return count == null ? 0 : count;
    }

    @Override
    public boolean markRead(long personId, long notificationId) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.NOTIFICACION
                SET fecha_lectura = COALESCE(fecha_lectura, LOCALTIMESTAMP)
                WHERE id_notificacion = ? AND id_persona = ?
                """, notificationId, personId) > 0;
    }

    @Override
    public int markAllRead(long personId) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.NOTIFICACION
                SET fecha_lectura = LOCALTIMESTAMP
                WHERE id_persona = ? AND fecha_lectura IS NULL
                """, personId);
    }

    private static void setNullableLong(java.sql.PreparedStatement ps, int index, Long value)
            throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.NUMERIC);
        } else {
            ps.setLong(index, value);
        }
    }

    private static Row mapRow(ResultSet rs) throws SQLException {
        long caseId = rs.getLong("id_caso");
        Long nullableCaseId = rs.wasNull() ? null : caseId;
        long requestId = rs.getLong("id_solicitud");
        Long nullableRequestId = rs.wasNull() ? null : requestId;
        Timestamp readAt = rs.getTimestamp("fecha_lectura");
        return new Row(rs.getLong("id_notificacion"), rs.getString("codigo"), rs.getString("titulo"),
                rs.getString("mensaje"), rs.getString("ruta"), nullableCaseId, nullableRequestId,
                rs.getTimestamp("fecha_creacion").toLocalDateTime(), readAt != null);
    }
}
