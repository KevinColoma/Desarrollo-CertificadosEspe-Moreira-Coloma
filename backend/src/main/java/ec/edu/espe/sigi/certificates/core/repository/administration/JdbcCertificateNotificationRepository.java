/**
 * Archivo: JdbcCertificateNotificationRepository.java. Modulo: certificados.
 * Consulta exclusiva H2, con titularidad por caso y lectura idempotente.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.util.List;

public final class JdbcCertificateNotificationRepository implements CertificateNotificationRepository {
    private final JdbcTemplate jdbc;
    private static final String SIGNED = """
        FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION d
        JOIN SIGI4C_OWNER.SOLICITUD_CERTIFICADO s ON s.id_solicitud=d.id_solicitud
        JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso AND c.id_persona_solicitante=s.id_persona
        JOIN SIGI4C_OWNER.CERTIFICADO cert ON cert.id_certificado=d.id_certificado AND cert.id_solicitud=s.id_solicitud
        WHERE c.id_analista=? AND s.estado='EMITIDA'
        """;
    public JdbcCertificateNotificationRepository(DataSource source) {
        try (var connection = source.getConnection()) {
            if (!"H2".equals(connection.getMetaData().getDatabaseProductName()))
                throw new IllegalStateException("Certificate notifications require synthetic H2.");
        } catch (java.sql.SQLException ex) { throw new IllegalStateException("Cannot verify notification storage.", ex); }
        jdbc = new JdbcTemplate(source);
    }
    @Override public List<Signed> unread(long actorId) {
        return jdbc.query("""
            SELECT s.id_solicitud,s.id_caso,d.confirmed_at
            """ + SIGNED + """
            AND NOT EXISTS (SELECT 1 FROM SIGI4C_OWNER.DEMO_NOTIFICATION_READ n
                            WHERE n.actor_id=? AND n.id_solicitud=s.id_solicitud)
            ORDER BY d.confirmed_at DESC,s.id_solicitud DESC
            """, (rs,row) -> new Signed(rs.getLong(1),rs.getLong(2),rs.getTimestamp(3).toLocalDateTime()),actorId,actorId);
    }
    @Override public boolean markRead(long actorId,long requestId) {
        // MERGE solo de dos claves: no reescribe recibos, certificados ni fechas de firma.
        return jdbc.update("""
            MERGE INTO SIGI4C_OWNER.DEMO_NOTIFICATION_READ (actor_id,id_solicitud)
            KEY (actor_id,id_solicitud)
            SELECT ?,s.id_solicitud
            """ + SIGNED + " AND s.id_solicitud=?",actorId,actorId,requestId)>0;
    }
}
