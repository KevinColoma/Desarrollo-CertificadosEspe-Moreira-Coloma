/**
 * Archivo: AdminNotificationRepository.java. Modulo: certificados.
 * Consulta JDBC de firmas confirmadas y estado de lectura por analista para administracion.
 */
package ec.edu.espe.sigi.certificates.core.repository.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminNotificationDTO.Notice;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.List;

@Repository
public class AdminNotificationRepository {

    private final JdbcTemplate jdbc;

    public AdminNotificationRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public List<Notice> findNotices() {
        return jdbc.query("""
                SELECT s.id_solicitud, s.id_caso,
                       applicant.nombres || ' ' || applicant.apellidos AS applicant_name,
                       analyst.nombres || ' ' || analyst.apellidos AS analyst_name,
                       NVL(cert.identificador, 'PENDIENTE') AS identifier,
                       d.confirmed_at,
                       CASE WHEN n.actor_id IS NULL THEN 0 ELSE 1 END AS read_by_analyst
                FROM CERTIFICADOS.CONFIRMACION_FIRMA d
                JOIN CERTIFICADOS.SOLICITUD_CERTIFICADO s ON s.id_solicitud = d.id_solicitud
                JOIN CERTIFICADOS.CASO_ADMINISTRATIVO c ON c.id_caso = s.id_caso
                    AND c.id_persona_solicitante = s.id_persona
                JOIN CERTIFICADOS.PERSONA applicant ON applicant.id_persona = s.id_persona
                LEFT JOIN CERTIFICADOS.PERSONA analyst ON analyst.id_persona = c.id_analista
                LEFT JOIN CERTIFICADOS.CERTIFICADO cert ON cert.id_solicitud = s.id_solicitud
                LEFT JOIN CERTIFICADOS.NOTIFICACION_LECTURA n ON n.id_solicitud = s.id_solicitud
                    AND n.actor_id = c.id_analista
                ORDER BY d.confirmed_at DESC, s.id_solicitud DESC
                FETCH FIRST 100 ROWS ONLY
                """, (rs, row) -> new Notice(rs.getLong(1), rs.getLong(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getTimestamp(6).toLocalDateTime(),
                rs.getInt(7) == 1));
    }

    public long countSigned() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.CONFIRMACION_FIRMA", Long.class);
        return count == null ? 0 : count;
    }

    public long countUnreadNotices() {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.CONFIRMACION_FIRMA d
                JOIN CERTIFICADOS.SOLICITUD_CERTIFICADO s ON s.id_solicitud = d.id_solicitud
                JOIN CERTIFICADOS.CASO_ADMINISTRATIVO c ON c.id_caso = s.id_caso
                    AND c.id_persona_solicitante = s.id_persona
                WHERE NOT EXISTS (SELECT 1 FROM CERTIFICADOS.NOTIFICACION_LECTURA n
                                  WHERE n.id_solicitud = s.id_solicitud AND n.actor_id = c.id_analista)
                """, Long.class);
        return count == null ? 0 : count;
    }
}
