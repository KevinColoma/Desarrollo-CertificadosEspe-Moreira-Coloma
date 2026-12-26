package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/** JDBC explicitamente ensamblado sobre H2. Cada lectura exige caso, solicitud, titular y analista. */
public class JdbcExternalReviewRepository implements ExternalReviewRepository {
    private final JdbcTemplate jdbc;
    private final DirectorDemoRepository signatures;
    static final String FROM = """
             FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
             JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso AND c.id_persona_solicitante=s.id_persona
             JOIN SIGI4C_OWNER.PARTICIPACION p ON p.id_participacion=s.id_participacion AND p.id_persona=s.id_persona
            """;
    static final String SCOPE = " c.id_caso=? AND s.id_solicitud=? AND c.id_analista=? ";
    public JdbcExternalReviewRepository(DataSource source) { this(source,false); }
    public JdbcExternalReviewRepository(DataSource source,boolean signatureMetadata) {
        jdbc = new JdbcTemplate(source);
        signatures=signatureMetadata ? new JdbcDirectorDemoRepository(source) : null;
    }
    @Override public ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.Signature signature(
            long caseId,long requestId,long actorId) {
        if(signatures==null || request(caseId,requestId,actorId,false)==null) return null;
        return signatures.signature(requestId);
    }
    @Override public Request request(long caseId, long requestId, long actorId, boolean lock) {
        var rows = jdbc.query("SELECT s.id_solicitud,s.id_persona,s.id_participacion,s.estado,s.fecha_solicitud"
                + FROM + " WHERE " + SCOPE + (lock ? " FOR UPDATE" : ""), (rs, row) ->
                new Request(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getString(4),rs.getTimestamp(5).toLocalDateTime()),
                caseId,requestId,actorId);
        return rows.isEmpty() ? null : rows.get(0);
    }
    @Override public List<Review> history(long caseId, long requestId, long actorId) {
        return jdbc.query("SELECT r.id_revision,r.id_analista,r.fecha_revision,r.resolucion,r.motivo"
                + FROM + " JOIN SIGI4C_OWNER.REVISION_ADMINISTRATIVA r ON r.id_solicitud=s.id_solicitud WHERE "
                + SCOPE + " ORDER BY r.fecha_revision,r.id_revision", (rs,row) -> new Review(rs.getLong(1),
                rs.getLong(2),rs.getTimestamp(3).toLocalDateTime(),Resolution.valueOf(rs.getString(4)),rs.getString(5)),
                caseId,requestId,actorId);
    }
    @Override public Certificate certificate(long caseId, long requestId, long actorId) {
        var rows = jdbc.query("SELECT cert.id_certificado,cert.identificador,cert.fecha_emision" + FROM
                + " JOIN SIGI4C_OWNER.CERTIFICADO cert ON cert.id_solicitud=s.id_solicitud WHERE " + SCOPE,
                (rs,row) -> new Certificate(rs.getLong(1),rs.getString(2),rs.getTimestamp(3).toLocalDateTime()),
                caseId,requestId,actorId);
        return rows.isEmpty() ? null : rows.get(0);
    }
    @Override public void insertReview(long requestId,long actorId,LocalDateTime now,Resolution resolution,String reason) {
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.REVISION_ADMINISTRATIVA
                (id_solicitud,id_analista,fecha_revision,resolucion,motivo) VALUES (?,?,?,?,?)
                """,requestId,actorId,Timestamp.valueOf(now),resolution.name(),reason);
    }
    @Override public Clarification clarification(long caseId,long requestId,long actorId) {
        return new JdbcAdministrativeFollowupRepository(jdbc).clarification(
                new ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope(actorId,false),caseId,requestId);
    }
    @Override public int transition(long caseId,long requestId,long actorId,String previous,String next) {
        return jdbc.update("""
                UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado=?
                WHERE id_solicitud=? AND id_caso=? AND estado=? AND EXISTS
                (SELECT 1 FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c
                 WHERE c.id_caso=? AND c.id_analista=? AND c.estado='EN_REVISION'
                 AND c.id_persona_solicitante=SIGI4C_OWNER.SOLICITUD_CERTIFICADO.id_persona)
                """,next,requestId,caseId,previous,caseId,actorId);
    }
    @Override public void insertCertificate(long requestId,String identifier,LocalDateTime now) {
        jdbc.update("INSERT INTO SIGI4C_OWNER.CERTIFICADO (id_solicitud,identificador,fecha_emision) VALUES (?,?,?)",
                requestId,identifier,Timestamp.valueOf(now));
    }
    @Override public PdfSource pdfSource(long caseId,long requestId,long actorId) {
        return new JdbcExternalCertificateSource(jdbc).find(caseId,requestId,actorId);
    }
    @Override public PdfSource pendingPreviewSource(long caseId,long requestId,long analystId) {
        return new JdbcExternalCertificateSource(jdbc).findPending(caseId,requestId,analystId);
    }
}
