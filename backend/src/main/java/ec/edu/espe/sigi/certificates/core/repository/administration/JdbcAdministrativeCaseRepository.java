package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.*;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/** Adaptador JDBC sin escaneo automatico; usa exclusivamente la H2 del host demo. */
public class JdbcAdministrativeCaseRepository implements AdministrativeCaseRepository {
    private final JdbcTemplate jdbc;
    private static final String SCOPE = """
             (? OR c.id_analista=?)
            """;
    private static final String SELECT_CASE = """
            SELECT c.*, p.nombres || ' ' || p.apellidos solicitante,
              a.nombres || ' ' || a.apellidos analista
            FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c
            JOIN SIGI4C_OWNER.PERSONA p ON p.id_persona=c.id_persona_solicitante
            LEFT JOIN SIGI4C_OWNER.PERSONA a ON a.id_persona=c.id_analista
            """;
    private static final RowMapper<Case> CASE = (rs, row) -> new Case(
            rs.getLong("id_caso"), rs.getString("asunto"), rs.getLong("id_persona_solicitante"),
            rs.getString("solicitante"), time(rs,"fecha_recepcion"), rs.getString("estado"),
            rs.getObject("id_analista", Long.class), rs.getString("analista"),
            rs.getObject("id_asignador", Long.class), time(rs,"fecha_asignacion"), time(rs,"fecha_inicio_atencion"),time(rs,"fecha_cierre"));

    public JdbcAdministrativeCaseRepository(DataSource source) { jdbc = new JdbcTemplate(source); }
    @Override public long count(Scope scope) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c WHERE "+SCOPE,
                Long.class, scope.allCases(), scope.personId());
    }
    @Override public List<Case> list(Scope scope, int page, int size) {
        return jdbc.query(SELECT_CASE+" WHERE "+SCOPE+" ORDER BY c.fecha_recepcion DESC,c.id_caso DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                CASE, scope.allCases(), scope.personId(), (long) page*size, size);
    }
    @Override public Detail detail(Scope scope, long caseId) {
        var cases = jdbc.query(SELECT_CASE+" WHERE c.id_caso=? AND "+SCOPE, CASE, caseId, scope.allCases(), scope.personId());
        if (cases.isEmpty()) return null;
        // El mismo predicado protege solicitudes y participaciones, no solo la cabecera.
        var requests = jdbc.query("""
                SELECT s.id_solicitud,s.id_participacion,s.estado,
                  COALESCE(a.categoria,'PROYECTO') categoria,
                  COALESCE(a.nombre,p.nombre,'Participacion') titulo,
                  part.fecha_inicio_participacion,part.fecha_fin_participacion
                FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
                JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso AND c.id_persona_solicitante=s.id_persona
                JOIN SIGI4C_OWNER.PARTICIPACION part ON part.id_participacion=s.id_participacion AND part.id_persona=s.id_persona
                LEFT JOIN SIGI4C_OWNER.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad=part.id_actividad
                LEFT JOIN SIGI4C_OWNER.PROYECTO_INVESTIGACION p ON p.id_proyecto=part.id_proyecto
                WHERE c.id_caso=? AND
                """+SCOPE+" ORDER BY s.id_participacion", (rs,row) -> new Request(
                rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getObject(6, java.time.LocalDate.class), rs.getObject(7, java.time.LocalDate.class),
                functions(scope, caseId, rs.getLong(2)),
                new JdbcAdministrativeFollowupRepository(jdbc).clarification(scope,caseId,rs.getLong(1))),
                caseId, scope.allCases(), scope.personId());
        String summary = jdbc.queryForObject("SELECT c.observacion FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c WHERE c.id_caso=? AND "+SCOPE,
                String.class, caseId, scope.allCases(), scope.personId());
        return new Detail(cases.get(0), summary, requests);
    }
    private List<String> functions(Scope scope, long caseId, long participationId) {
        return jdbc.queryForList("""
                SELECT f.funcion FROM SIGI4C_OWNER.PARTICIPACION_FUNCION f
                JOIN SIGI4C_OWNER.SOLICITUD_CERTIFICADO s ON s.id_participacion=f.id_participacion
                JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso AND c.id_persona_solicitante=s.id_persona
                WHERE c.id_caso=? AND s.id_participacion=? AND
                """+SCOPE+" ORDER BY f.funcion", String.class, caseId, participationId, scope.allCases(), scope.personId());
    }
    @Override public Locked lock(Scope scope, long caseId) {
        var rows = jdbc.query("""
                SELECT c.estado,c.id_analista,c.id_asignador,c.fecha_asignacion,c.fecha_inicio_atencion
                FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c WHERE c.id_caso=? AND
                """+SCOPE+" FOR UPDATE", (rs,row) -> new Locked(rs.getString(1), rs.getObject(2,Long.class),
                rs.getObject(3,Long.class), time(rs,"fecha_asignacion"),time(rs,"fecha_inicio_atencion")),
                caseId, scope.allCases(), scope.personId());
        return rows.isEmpty() ? null : rows.get(0);
    }
    @Override public int assign(long caseId, long analystId, long assignerId, LocalDateTime now) {
        return jdbc.update("""
                UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO
                SET id_analista=?,id_asignador=?,fecha_asignacion=?,estado='ASIGNADO'
                WHERE id_caso=? AND estado='RECIBIDO' AND id_analista IS NULL AND id_asignador IS NULL
                  AND fecha_asignacion IS NULL AND fecha_inicio_atencion IS NULL
                """, analystId, assignerId, Timestamp.valueOf(now), caseId);
    }
    @Override public boolean lockEnabledAnalyst(long analystId) {
        return !jdbc.queryForList("""
                SELECT pr.id_persona FROM SIGI4C_OWNER.PERSONA_ROL pr
                JOIN SIGI4C_OWNER.ROL r ON r.id_rol=pr.id_rol
                WHERE pr.id_persona=? AND r.nombre='ANALISTA' FOR UPDATE
                """,Long.class,analystId).isEmpty();
    }
    @Override public int start(long caseId, long analystId, LocalDateTime now) {
        return jdbc.update("""
                UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET fecha_inicio_atencion=?,estado='EN_REVISION'
                WHERE id_caso=? AND id_analista=? AND estado='ASIGNADO'
                  AND fecha_asignacion IS NOT NULL AND fecha_inicio_atencion IS NULL
                """, Timestamp.valueOf(now), caseId, analystId);
    }
    private static LocalDateTime time(ResultSet rs,String column) throws SQLException {
        var value = rs.getTimestamp(column); return value == null ? null : value.toLocalDateTime();
    }
}
