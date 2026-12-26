/**
 * Archivo: JdbcExternalReviewRepository.java. Modulo: certificados.
 * Persistencia JDBC de la revision externa sobre el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

public class JdbcExternalReviewRepository implements ExternalReviewRepository {
    private final JdbcTemplate jdbc;
    private final DirectorDemoRepository signatures;

    static final String FROM = """
             FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
             JOIN CERTIFICADOS.CASO_ADMINISTRATIVO c ON c.id_caso = s.id_caso
                 AND c.id_persona_solicitante = s.id_persona
             JOIN CERTIFICADOS.PARTICIPACION p ON p.id_participacion = s.id_participacion
                 AND p.id_persona = s.id_persona
            """;
    static final String SCOPE = " c.id_caso = ? AND s.id_solicitud = ? AND c.id_analista = ? ";

    public JdbcExternalReviewRepository(DataSource source) {
        this(source, false);
    }

    public JdbcExternalReviewRepository(DataSource source, boolean signatureMetadata) {
        jdbc = new JdbcTemplate(source);
        signatures = signatureMetadata ? new JdbcDirectorDemoRepository(source) : null;
    }

    @Override
    public ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.Signature signature(
            long caseId, long requestId, long actorId) {
        if (signatures == null || request(caseId, requestId, actorId, false) == null) {
            return null;
        }
        return signatures.signature(requestId);
    }

    @Override
    public Request request(long caseId, long requestId, long actorId, boolean lock) {
        var rows = jdbc.query("SELECT s.id_solicitud, s.id_persona, s.id_participacion, s.estado, s.fecha_solicitud"
                + FROM + " WHERE " + SCOPE + (lock ? " FOR UPDATE" : ""), (rs, row) ->
                new Request(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4),
                        rs.getTimestamp(5).toLocalDateTime()),
                caseId, requestId, actorId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public List<Review> history(long caseId, long requestId, long actorId) {
        return jdbc.query("SELECT r.id_revision, r.id_analista, r.fecha_revision, r.resolucion, r.motivo"
                + FROM + " JOIN CERTIFICADOS.REVISION_ADMINISTRATIVA r ON r.id_solicitud = s.id_solicitud WHERE "
                + SCOPE + " ORDER BY r.fecha_revision, r.id_revision", (rs, row) -> new Review(rs.getLong(1),
                rs.getLong(2), rs.getTimestamp(3).toLocalDateTime(), Resolution.valueOf(rs.getString(4)),
                rs.getString(5)), caseId, requestId, actorId);
    }

    @Override
    public Certificate certificate(long caseId, long requestId, long actorId) {
        var rows = jdbc.query("SELECT cert.id_certificado, cert.identificador, cert.fecha_emision" + FROM
                + " JOIN CERTIFICADOS.CERTIFICADO cert ON cert.id_solicitud = s.id_solicitud WHERE " + SCOPE,
                (rs, row) -> new Certificate(rs.getLong(1), rs.getString(2),
                        rs.getTimestamp(3).toLocalDateTime()), caseId, requestId, actorId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public void insertReview(long requestId, long actorId, LocalDateTime now, Resolution resolution, String reason) {
        jdbc.update("""
                INSERT INTO CERTIFICADOS.REVISION_ADMINISTRATIVA
                    (id_solicitud, id_analista, fecha_revision, resolucion, motivo)
                VALUES (?, ?, ?, ?, ?)
                """, requestId, actorId, Timestamp.valueOf(now), resolution.name(), reason);
    }

    @Override
    public Clarification clarification(long caseId, long requestId, long actorId) {
        return new JdbcAdministrativeFollowupRepository(jdbc).clarification(
                new ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope(
                        actorId, false), caseId, requestId);
    }

    @Override
    public int transition(long caseId, long requestId, long actorId, String previous, String next) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.SOLICITUD_CERTIFICADO s SET estado = ?
                WHERE s.id_solicitud = ? AND s.id_caso = ? AND s.estado = ? AND EXISTS
                (SELECT 1 FROM CERTIFICADOS.CASO_ADMINISTRATIVO c
                 WHERE c.id_caso = ? AND c.id_analista = ? AND c.estado = 'EN_REVISION'
                   AND c.id_persona_solicitante = s.id_persona)
                """, next, requestId, caseId, previous, caseId, actorId);
    }

    @Override
    public void insertCertificate(long requestId, String identifier, LocalDateTime now) {
        int inserted = jdbc.update("""
                INSERT INTO CERTIFICADOS.CERTIFICADO
                    (id_solicitud, identificador, fecha_emision, id_director_firmante)
                SELECT ?, ?, ?, id_director_firmante FROM CERTIFICADOS.DIRECTOR_FIRMANTE
                WHERE estado = 'ACTIVO'
                """, requestId, identifier, Timestamp.valueOf(now));
        if (inserted != 1) {
            throw new IllegalStateException("No existe un director firmante activo para emitir el certificado.");
        }
    }

    @Override
    public PdfSource pdfSource(long caseId, long requestId, long actorId) {
        return new JdbcExternalCertificateSource(jdbc).find(caseId, requestId, actorId);
    }

    @Override
    public PdfSource pendingPreviewSource(long caseId, long requestId, long analystId) {
        return new JdbcExternalCertificateSource(jdbc).findPending(caseId, requestId, analystId);
    }
}
