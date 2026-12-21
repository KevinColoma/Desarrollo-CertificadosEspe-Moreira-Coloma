/**
 * Archivo: JdbcDirectorDemoRepository.java. Modulo: certificados.
 * Consultas H2 sin estereotipo ni acceso a esquemas institucionales.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

public final class JdbcDirectorDemoRepository implements DirectorDemoRepository {
    private final JdbcTemplate jdbc;
    private static final String PENDING = """
        FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
        JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso AND c.id_persona_solicitante=s.id_persona
        JOIN SIGI4C_OWNER.PARTICIPACION part ON part.id_participacion=s.id_participacion AND part.id_persona=s.id_persona
        JOIN SIGI4C_OWNER.PERSONA p ON p.id_persona=s.id_persona
        JOIN SIGI4C_OWNER.PERSONA analyst ON analyst.id_persona=c.id_analista
        JOIN SIGI4C_OWNER.REVISION_ADMINISTRATIVA r ON r.id_solicitud=s.id_solicitud
        LEFT JOIN SIGI4C_OWNER.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad=part.id_actividad
        LEFT JOIN SIGI4C_OWNER.PROYECTO_INVESTIGACION pr ON pr.id_proyecto=part.id_proyecto
        WHERE s.estado='APROBADA' AND c.estado='EN_REVISION' AND r.resolucion='EMITIR'
          AND NOT EXISTS (SELECT 1 FROM SIGI4C_OWNER.REVISION_ADMINISTRATIVA newer
                          WHERE newer.id_solicitud=s.id_solicitud AND newer.id_revision>r.id_revision)
          AND NOT EXISTS (SELECT 1 FROM SIGI4C_OWNER.CERTIFICADO cert WHERE cert.id_solicitud=s.id_solicitud)
        """;
    public JdbcDirectorDemoRepository(DataSource source) {
        try (var connection = source.getConnection()) {
            if (!"H2".equals(connection.getMetaData().getDatabaseProductName()))
                throw new IllegalStateException("Director demo requires H2.");
        } catch (java.sql.SQLException ex) { throw new IllegalStateException("Cannot verify demo storage.", ex); }
        jdbc = new JdbcTemplate(source);
    }
    @Override public Dashboard dashboard() {
        var totals = jdbc.queryForObject("""
            SELECT COUNT(*), COALESCE(SUM(CASE WHEN estado IN ('CERRADO','LIQUIDADO') THEN 1 ELSE 0 END),0),
                   COALESCE(SUM(CASE WHEN estado='EN_EJECUCION' THEN 1 ELSE 0 END),0)
            FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION
            """, (rs,row) -> new long[]{rs.getLong(1),rs.getLong(2),rs.getLong(3)});
        var departments = jdbc.query("""
            SELECT COALESCE(d.department,'Sin departamento'),COUNT(*)
            FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION p
            LEFT JOIN SIGI4C_OWNER.DEMO_PROJECT_DEPARTMENT d ON d.id_proyecto=p.id_proyecto
            GROUP BY COALESCE(d.department,'Sin departamento') ORDER BY 1
            """, (rs,row) -> new Department(rs.getString(1),rs.getLong(2)));
        return new Dashboard(totals[0],totals[1],totals[2],departments);
    }
    @Override public List<Pending> pending(int page,int size) {
        return jdbc.query("""
            SELECT c.id_caso,s.id_solicitud,r.id_revision,p.nombres || ' ' || p.apellidos,
                   COALESCE(a.nombre,pr.nombre,'Participación'),analyst.nombres || ' ' || analyst.apellidos,r.fecha_revision
            """ + PENDING + " ORDER BY r.fecha_revision,s.id_solicitud OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
            (rs,row) -> new Pending(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getString(4),
                    rs.getString(5),rs.getString(6),rs.getTimestamp(7).toLocalDateTime()),(long)page*size,size);
    }
    @Override public long pendingCount() { return jdbc.queryForObject("SELECT COUNT(*) "+PENDING,Long.class); }
    @Override public boolean lockDirector(long actor) {
        return !jdbc.queryForList("""
            SELECT pr.id_persona FROM SIGI4C_OWNER.PERSONA_ROL pr JOIN SIGI4C_OWNER.ROL r ON r.id_rol=pr.id_rol
            WHERE pr.id_persona=? AND r.nombre='DIRECTOR_INVESTIGACION' FOR UPDATE
            """,Long.class,actor).isEmpty();
    }
    @Override public Signature signature(long requestId) {
        var rows=jdbc.query("""
            SELECT s.id_caso,s.id_solicitud,d.id_revision,d.actor_id,d.confirmed_at,cert.id_certificado,cert.identificador
            FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION d
            JOIN SIGI4C_OWNER.SOLICITUD_CERTIFICADO s ON s.id_solicitud=d.id_solicitud
            JOIN SIGI4C_OWNER.CERTIFICADO cert ON cert.id_certificado=d.id_certificado AND cert.id_solicitud=s.id_solicitud
            WHERE s.id_solicitud=?
            """,(rs,row) -> new Signature(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getLong(4),
                    rs.getTimestamp(5).toLocalDateTime(),rs.getLong(6),rs.getString(7)),requestId);
        return rows.isEmpty()?null:rows.get(0);
    }
    @Override public void insertSignature(long requestId,long reviewId,long actor,LocalDateTime now) {
        jdbc.update("""
            INSERT INTO SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION
            (id_solicitud,id_revision,actor_id,confirmed_at,id_certificado)
            SELECT id_solicitud,?,?,?,id_certificado FROM SIGI4C_OWNER.CERTIFICADO WHERE id_solicitud=?
            """,reviewId,actor,Timestamp.valueOf(now),requestId);
    }
}
