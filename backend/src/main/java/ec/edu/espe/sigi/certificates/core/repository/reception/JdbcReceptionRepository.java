/**
 * Archivo: JdbcReceptionRepository.java. Modulo: certificados.
 * Persistencia JDBC de recepcion externa (caso, solicitudes y recibo) en CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.reception;

import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class JdbcReceptionRepository implements ReceptionRepository {
    private final JdbcTemplate jdbc;

    public JdbcReceptionRepository(DataSource source) {
        jdbc = new JdbcTemplate(source);
    }

    @Override
    public List<ApplicantCandidate> searchApplicants(String query) {
        String escaped = query.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        String pattern = "%" + escaped + "%";
        return jdbc.query("""
                SELECT p.id_persona, p.cedula, p.id_docente, p.nombres || ' ' || p.apellidos,
                       p.correo, p.departamento,
                       (SELECT COUNT(*) FROM CERTIFICADOS.PARTICIPACION pa
                        WHERE pa.id_persona = p.id_persona
                          AND NOT EXISTS (SELECT 1 FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
                                          WHERE s.id_persona = pa.id_persona
                                            AND s.id_participacion = pa.id_participacion)) disponibles
                FROM CERTIFICADOS.PERSONA p
                WHERE LOWER(p.nombres || ' ' || p.apellidos) LIKE ? ESCAPE '\\'
                   OR LOWER(p.apellidos || ' ' || p.nombres) LIKE ? ESCAPE '\\'
                   OR LOWER(p.cedula) LIKE ? ESCAPE '\\'
                   OR TO_CHAR(p.id_persona) LIKE ? ESCAPE '\\'
                   OR LOWER(NVL(p.id_docente, ' ')) LIKE ? ESCAPE '\\'
                   OR LOWER(NVL(p.correo, ' ')) LIKE ? ESCAPE '\\'
                   OR LOWER(NVL(p.departamento, ' ')) LIKE ? ESCAPE '\\'
                ORDER BY p.apellidos, p.nombres, p.id_persona
                FETCH FIRST 20 ROWS ONLY
                """, (rs, row) -> new ApplicantCandidate(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getString(6), rs.getLong(7)),
                pattern, pattern, pattern, pattern, pattern, pattern, pattern);
    }

    @Override
    public Applicant applicant(String identification) {
        var people = jdbc.query("""
                SELECT id_persona, cedula, nombres, apellidos FROM CERTIFICADOS.PERSONA
                WHERE cedula = ?
                """, (rs, row) -> new Applicant(rs.getLong(1), rs.getString(2),
                rs.getString(3) + " " + rs.getString(4), java.util.List.of()), identification);
        if (people.isEmpty()) {
            return null;
        }
        var person = people.get(0);
        var participations = jdbc.query("""
                SELECT p.id_participacion, COALESCE(a.categoria, 'PROYECTO') categoria,
                       COALESCE(a.nombre, pr.nombre, 'Participación') titulo
                FROM CERTIFICADOS.PARTICIPACION p
                LEFT JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = p.id_actividad
                LEFT JOIN CERTIFICADOS.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = p.id_proyecto
                WHERE p.id_persona = ? AND NOT EXISTS (
                  SELECT 1 FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
                  WHERE s.id_persona = p.id_persona AND s.id_participacion = p.id_participacion)
                ORDER BY p.id_participacion
                """, (rs, row) -> new Participation(rs.getLong(1), rs.getString(2), rs.getString(3)),
                person.personId());
        return new Applicant(person.personId(), person.identification(), person.name(), participations);
    }

    @Override
    public boolean lockApplicant(long personId) {
        return !jdbc.queryForList(
                "SELECT id_persona FROM CERTIFICADOS.PERSONA WHERE id_persona = ? FOR UPDATE",
                Long.class, personId).isEmpty();
    }

    @Override
    public boolean available(long personId, long participationId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.PARTICIPACION p
                WHERE p.id_persona = ? AND p.id_participacion = ? AND NOT EXISTS (
                SELECT 1 FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
                WHERE s.id_persona = p.id_persona AND s.id_participacion = p.id_participacion)
                """, Long.class, personId, participationId);
        return count != null && count == 1;
    }

    @Override
    public Receipt receipt(UUID key) {
        var rows = jdbc.query("""
                SELECT actor_id, fingerprint, id_caso FROM CERTIFICADOS.RECEPCION_CASO WHERE retry_key = ?
                """, (rs, row) -> new Receipt(rs.getLong(1), rs.getString(2), rs.getLong(3)), key.toString());
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public long insertCase(Create input, LocalDateTime receivedAt) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    INSERT INTO CERTIFICADOS.CASO_ADMINISTRATIVO
                        (id_persona_solicitante, fecha_recepcion, estado, asunto, observacion)
                    VALUES (?, ?, 'RECIBIDO', ?, ?)
                    """, new String[]{"ID_CASO"});
            ps.setLong(1, input.personId());
            ps.setTimestamp(2, Timestamp.valueOf(receivedAt));
            ps.setString(3, input.subject());
            ps.setString(4, input.summary());
            return ps;
        }, keys);
        var key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("No se obtuvo el identificador del caso registrado.");
        }
        return key.longValue();
    }

    @Override
    public void insertRequest(long caseId, long personId, long participationId, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO CERTIFICADOS.SOLICITUD_CERTIFICADO
                    (id_persona, id_participacion, id_caso, fecha_solicitud, estado)
                VALUES (?, ?, ?, ?, 'REGISTRADA')
                """, personId, participationId, caseId, Timestamp.valueOf(now));
    }

    @Override
    public void insertReceipt(UUID key, long actorId, String fingerprint, long caseId, String sender) {
        jdbc.update("""
                INSERT INTO CERTIFICADOS.RECEPCION_CASO
                    (retry_key, actor_id, fingerprint, id_caso, remitente)
                VALUES (?, ?, ?, ?, ?)
                """, key.toString(), actorId, fingerprint, caseId, sender);
    }

    @Override
    public Detail detail(long caseId) {
        var requests = jdbc.query("""
                SELECT id_solicitud, id_participacion, estado FROM CERTIFICADOS.SOLICITUD_CERTIFICADO
                WHERE id_caso = ? ORDER BY id_participacion
                """, (rs, row) -> new Request(rs.getLong(1), rs.getLong(2), rs.getString(3)), caseId);
        return jdbc.queryForObject("""
                SELECT c.id_caso, c.id_persona_solicitante, p.nombres, p.apellidos, r.remitente,
                       c.asunto, c.observacion, c.fecha_recepcion, c.estado
                FROM CERTIFICADOS.CASO_ADMINISTRATIVO c
                JOIN CERTIFICADOS.PERSONA p ON p.id_persona = c.id_persona_solicitante
                JOIN CERTIFICADOS.RECEPCION_CASO r ON r.id_caso = c.id_caso WHERE c.id_caso = ?
                """, (rs, row) -> new Detail(rs.getLong(1), rs.getLong(2),
                rs.getString(3) + " " + rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7),
                rs.getTimestamp(8).toLocalDateTime(), rs.getString(9), requests), caseId);
    }
}
