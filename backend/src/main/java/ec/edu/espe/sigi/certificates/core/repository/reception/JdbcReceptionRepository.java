package ec.edu.espe.sigi.certificates.core.repository.reception;

import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import javax.sql.DataSource;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.UUID;

/** Solo se construye explicitamente en el host H2. No tiene estereotipo de escaneo. */
public class JdbcReceptionRepository implements ReceptionRepository {
    private final JdbcTemplate jdbc;
    private final long allowedApplicant;

    public JdbcReceptionRepository(DataSource source, long allowedApplicant) {
        jdbc = new JdbcTemplate(source);
        this.allowedApplicant = allowedApplicant;
    }

    @Override public Applicant applicant(String identification) {
        var people = jdbc.query("""
                SELECT id_persona, cedula, nombres, apellidos FROM SIGI4C_OWNER.PERSONA
                WHERE id_persona=? AND cedula=?
                """, (rs, row) -> new Applicant(rs.getLong(1), rs.getString(2),
                rs.getString(3) + " " + rs.getString(4), java.util.List.of()), allowedApplicant, identification);
        if (people.isEmpty()) return null;
        var person = people.get(0);
        var participations = jdbc.query("""
                SELECT p.id_participacion, COALESCE(a.categoria,'PROYECTO') categoria,
                       COALESCE(a.nombre,pr.nombre,'Participacion') titulo
                FROM SIGI4C_OWNER.PARTICIPACION p
                LEFT JOIN SIGI4C_OWNER.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad=p.id_actividad
                LEFT JOIN SIGI4C_OWNER.PROYECTO_INVESTIGACION pr ON pr.id_proyecto=p.id_proyecto
                WHERE p.id_persona=? AND NOT EXISTS (
                  SELECT 1 FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
                  WHERE s.id_persona=p.id_persona AND s.id_participacion=p.id_participacion)
                ORDER BY p.id_participacion
                """, (rs, row) -> new Participation(rs.getLong(1), rs.getString(2), rs.getString(3)), person.personId());
        return new Applicant(person.personId(), person.identification(), person.name(), participations);
    }

    @Override public boolean lockApplicant(long personId) {
        return personId == allowedApplicant && !jdbc.queryForList(
                "SELECT id_persona FROM SIGI4C_OWNER.PERSONA WHERE id_persona=? FOR UPDATE",
                Long.class, personId).isEmpty();
    }
    @Override public boolean available(long personId, long participationId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.PARTICIPACION p
                WHERE p.id_persona=? AND p.id_participacion=? AND NOT EXISTS (
                SELECT 1 FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
                WHERE s.id_persona=p.id_persona AND s.id_participacion=p.id_participacion)
                """, Long.class, personId, participationId) == 1;
    }
    @Override public Receipt receipt(UUID key) {
        var rows = jdbc.query("SELECT actor_id, fingerprint, id_caso FROM SIGI4C_OWNER.DEMO_RECEPCION_REGISTRO WHERE retry_key=?",
                (rs, row) -> new Receipt(rs.getLong(1), rs.getString(2), rs.getLong(3)), key.toString());
        return rows.isEmpty() ? null : rows.get(0);
    }
    @Override public long insertCase(Create input, LocalDateTime receivedAt) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    INSERT INTO SIGI4C_OWNER.CASO_ADMINISTRATIVO
                    (id_persona_solicitante,fecha_recepcion,estado,asunto,observacion) VALUES (?,?,'RECIBIDO',?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, input.personId()); ps.setTimestamp(2, Timestamp.valueOf(receivedAt));
            ps.setString(3, input.subject()); ps.setString(4, input.summary()); return ps;
        }, keys);
        return keys.getKey().longValue();
    }
    @Override public void insertRequest(long caseId, long personId, long participationId, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                (id_persona,id_participacion,id_caso,fecha_solicitud,estado) VALUES (?,?,?,?,'REGISTRADA')
                """, personId, participationId, caseId, Timestamp.valueOf(now));
    }
    @Override public void insertReceipt(UUID key, long actorId, String fingerprint, long caseId, String sender) {
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.DEMO_RECEPCION_REGISTRO
                (retry_key,actor_id,fingerprint,id_caso,remitente) VALUES (?,?,?,?,?)
                """, key.toString(), actorId, fingerprint, caseId, sender);
    }
    @Override public Detail detail(long caseId) {
        var requests = jdbc.query("""
                SELECT id_solicitud,id_participacion,estado FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                WHERE id_caso=? ORDER BY id_participacion
                """, (rs, row) -> new Request(rs.getLong(1), rs.getLong(2), rs.getString(3)), caseId);
        return jdbc.queryForObject("""
                SELECT c.id_caso,c.id_persona_solicitante,p.nombres,p.apellidos,r.remitente,
                c.asunto,c.observacion,c.fecha_recepcion,c.estado
                FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c
                JOIN SIGI4C_OWNER.PERSONA p ON p.id_persona=c.id_persona_solicitante
                JOIN SIGI4C_OWNER.DEMO_RECEPCION_REGISTRO r ON r.id_caso=c.id_caso WHERE c.id_caso=?
                """, (rs, row) -> new Detail(rs.getLong(1), rs.getLong(2), rs.getString(3)+" "+rs.getString(4),
                rs.getString(5), rs.getString(6), rs.getString(7), rs.getTimestamp(8).toLocalDateTime(),
                rs.getString(9), requests), caseId);
    }
}
