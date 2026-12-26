/**
 * Archivo: JdbcCertificateNotificationRepository.java. Modulo: certificados.
 * Consulta JDBC de firmas confirmadas y marcas de lectura idempotentes en CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.List;

public final class JdbcCertificateNotificationRepository implements CertificateNotificationRepository {
    private final JdbcTemplate jdbc;

    private static final String SIGNED = """
            FROM CERTIFICADOS.CONFIRMACION_FIRMA d
            JOIN CERTIFICADOS.SOLICITUD_CERTIFICADO s ON s.id_solicitud = d.id_solicitud
            JOIN CERTIFICADOS.CASO_ADMINISTRATIVO c ON c.id_caso = s.id_caso
                AND c.id_persona_solicitante = s.id_persona
            JOIN CERTIFICADOS.CERTIFICADO cert ON cert.id_certificado = d.id_certificado
                AND cert.id_solicitud = s.id_solicitud
            WHERE c.id_analista = ? AND s.estado = 'EMITIDA'
            """;

    public JdbcCertificateNotificationRepository(DataSource source) {
        jdbc = new JdbcTemplate(source);
    }

    @Override
    public List<Signed> unread(long actorId) {
        return jdbc.query("SELECT s.id_solicitud, s.id_caso, d.confirmed_at " + SIGNED + """
                AND NOT EXISTS (SELECT 1 FROM CERTIFICADOS.NOTIFICACION_LECTURA n
                                WHERE n.actor_id = ? AND n.id_solicitud = s.id_solicitud)
                ORDER BY d.confirmed_at DESC, s.id_solicitud DESC
                """, (rs, row) -> new Signed(rs.getLong(1), rs.getLong(2),
                rs.getTimestamp(3).toLocalDateTime()), actorId, actorId);
    }

    @Override
    public boolean markRead(long actorId, long requestId) {
        Long eligible = jdbc.queryForObject("SELECT COUNT(*) " + SIGNED + " AND s.id_solicitud = ?",
                Long.class, actorId, requestId);
        if (eligible == null || eligible == 0) {
            return false;
        }
        jdbc.update("""
                MERGE INTO CERTIFICADOS.NOTIFICACION_LECTURA n
                USING (SELECT CAST(? AS NUMBER) AS actor_id, CAST(? AS NUMBER) AS id_solicitud FROM DUAL) src
                ON (n.actor_id = src.actor_id AND n.id_solicitud = src.id_solicitud)
                WHEN NOT MATCHED THEN
                    INSERT (actor_id, id_solicitud, fecha_lectura)
                    VALUES (src.actor_id, src.id_solicitud, LOCALTIMESTAMP)
                """, actorId, requestId);
        return true;
    }
}
