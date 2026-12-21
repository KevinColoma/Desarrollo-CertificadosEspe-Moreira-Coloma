package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.Clarification;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Metadatos tecnicos H2; no tabla institucional ni migracion Oracle. */
public class JdbcAdministrativeFollowupRepository implements AdministrativeFollowupRepository {
    private final JdbcTemplate jdbc;
    private static final RowMapper<Clarification> CLARIFICATION=(rs,row) -> new Clarification(
            rs.getLong("id_aclaracion"),rs.getLong("id_revision_observada"),rs.getLong("actor_id"),
            rs.getTimestamp("fecha_registro").toLocalDateTime(),rs.getString("referencia"),rs.getString("resumen"));
    public JdbcAdministrativeFollowupRepository(DataSource source) { this(new JdbcTemplate(source)); }
    JdbcAdministrativeFollowupRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Override public Receipt receipt(UUID key) {
        var rows=jdbc.query("SELECT * FROM SIGI4C_OWNER.DEMO_ACLARACION_REGISTRO WHERE retry_key=?",
                (rs,row) -> new Receipt(key,rs.getLong("id_caso"),rs.getLong("id_solicitud"),CLARIFICATION.mapRow(rs,row)),key.toString());
        return rows.isEmpty() ? null : rows.get(0);
    }
    @Override public Clarification clarification(Scope scope,long caseId,long requestId) {
        var rows=jdbc.query("""
                SELECT a.* FROM SIGI4C_OWNER.DEMO_ACLARACION_REGISTRO a
                JOIN SIGI4C_OWNER.SOLICITUD_CERTIFICADO s ON s.id_solicitud=a.id_solicitud AND s.id_caso=a.id_caso
                JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso AND c.id_persona_solicitante=s.id_persona
                JOIN SIGI4C_OWNER.PARTICIPACION p ON p.id_participacion=s.id_participacion AND p.id_persona=s.id_persona
                WHERE c.id_caso=? AND s.id_solicitud=? AND (? OR c.id_analista=?)
                """,CLARIFICATION,caseId,requestId,scope.allCases(),scope.personId());
        return rows.isEmpty() ? null : rows.get(0);
    }
    @Override public String observation(long requestId) {
        return jdbc.queryForObject("SELECT observacion FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO WHERE id_solicitud=?",String.class,requestId);
    }
    @Override public void insertClarification(UUID key,long caseId,long requestId,long reviewId,long actorId,
            LocalDateTime now,String reference,String summary) {
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.DEMO_ACLARACION_REGISTRO
                (retry_key,id_caso,id_solicitud,id_revision_observada,actor_id,fecha_registro,referencia,resumen)
                VALUES (?,?,?,?,?,?,?,?)
                """,key.toString(),caseId,requestId,reviewId,actorId,Timestamp.valueOf(now),reference,summary);
    }
    @Override public int reopen(long caseId,long requestId,String observation) {
        return jdbc.update("""
                UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado='EN_REVISION',observacion=?
                WHERE id_solicitud=? AND id_caso=? AND estado='OBSERVADA'
                AND EXISTS (SELECT 1 FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c WHERE c.id_caso=?
                  AND c.estado='EN_REVISION' AND c.id_persona_solicitante=SIGI4C_OWNER.SOLICITUD_CERTIFICADO.id_persona)
                """,observation,requestId,caseId,caseId);
    }
    @Override public List<ClosureRequest> lockClosureRequests(long caseId,long actorId) {
        // Bloquear TODAS las solicitudes, sin JOIN que pudiera ocultar una relacion incoherente.
        jdbc.queryForList("SELECT id_solicitud FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO WHERE id_caso=? ORDER BY id_solicitud FOR UPDATE",
                Long.class,caseId);
        return jdbc.query("""
                SELECT s.id_solicitud,s.estado,s.id_persona,p.id_persona participacion_persona,
                  (SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO cert WHERE cert.id_solicitud=s.id_solicitud) certificados
                FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
                JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso
                LEFT JOIN SIGI4C_OWNER.PARTICIPACION p ON p.id_participacion=s.id_participacion
                WHERE c.id_caso=? AND c.id_analista=? ORDER BY s.id_solicitud
                """,(rs,row) -> new ClosureRequest(rs.getLong(1),rs.getString(2),rs.getLong(3),rs.getObject(4,Long.class),rs.getLong(5)),
                caseId,actorId);
    }
    @Override public long caseOwner(long caseId) {
        return jdbc.queryForObject("SELECT id_persona_solicitante FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO WHERE id_caso=?",Long.class,caseId);
    }
    @Override public LocalDateTime closedAt(long caseId) {
        var time=jdbc.queryForObject("SELECT fecha_cierre FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO WHERE id_caso=?",Timestamp.class,caseId);
        return time==null ? null : time.toLocalDateTime();
    }
    @Override public int close(long caseId,long actorId,LocalDateTime now) {
        return jdbc.update("""
                UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET estado='CERRADO',fecha_cierre=?
                WHERE id_caso=? AND id_analista=? AND estado='EN_REVISION' AND fecha_cierre IS NULL
                """,Timestamp.valueOf(now),caseId,actorId);
    }
}
