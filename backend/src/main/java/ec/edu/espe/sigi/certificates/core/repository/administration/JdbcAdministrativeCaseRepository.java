/**
 * Archivo: JdbcAdministrativeCaseRepository.java. Modulo: certificados.
 * Acceso JDBC al expediente administrativo (CASO_ADMINISTRATIVO) en el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.*;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class JdbcAdministrativeCaseRepository implements AdministrativeCaseRepository {
    private final JdbcTemplate jdbc;

    private static final String SELECT_CASE = """
            SELECT c.id_caso, c.asunto, c.id_persona_solicitante,
                   p.nombres || ' ' || p.apellidos AS solicitante,
                   c.fecha_recepcion, c.estado, c.id_analista,
                   a.nombres || ' ' || a.apellidos AS analista,
                   c.id_asignador, c.fecha_asignacion, c.fecha_inicio_atencion, c.fecha_cierre
            FROM CERTIFICADOS.CASO_ADMINISTRATIVO c
            JOIN CERTIFICADOS.PERSONA p ON p.id_persona = c.id_persona_solicitante
            LEFT JOIN CERTIFICADOS.PERSONA a ON a.id_persona = c.id_analista
            """;

    private static final RowMapper<Case> CASE = (rs, row) -> new Case(
            rs.getLong("id_caso"), rs.getString("asunto"), rs.getLong("id_persona_solicitante"),
            rs.getString("solicitante"), time(rs, "fecha_recepcion"), rs.getString("estado"),
            nullableLong(rs, "id_analista"), rs.getString("analista"),
            nullableLong(rs, "id_asignador"), time(rs, "fecha_asignacion"),
            time(rs, "fecha_inicio_atencion"), time(rs, "fecha_cierre"));

    @Autowired
    public JdbcAdministrativeCaseRepository(DataSource source) {
        this(new JdbcTemplate(source));
    }

    JdbcAdministrativeCaseRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long count(Scope scope, CaseFilter filter) {
        List<Object> args = new ArrayList<>();
        String filterSql = scopeFilter(scope, "c", args) + caseFilter(filter, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.CASO_ADMINISTRATIVO c"
                + " JOIN CERTIFICADOS.PERSONA p ON p.id_persona = c.id_persona_solicitante WHERE 1 = 1"
                + filterSql, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    @Override
    public List<Case> list(Scope scope, int page, int size, CaseFilter filter) {
        List<Object> args = new ArrayList<>();
        String filterSql = scopeFilter(scope, "c", args) + caseFilter(filter, args);
        args.add((long) page * size);
        args.add(size);
        return jdbc.query(SELECT_CASE + " WHERE 1 = 1" + filterSql
                + " ORDER BY c.fecha_recepcion DESC, c.id_caso DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                CASE, args.toArray());
    }

    private static String caseFilter(CaseFilter filter, List<Object> args) {
        if (filter == null) {
            return "";
        }
        StringBuilder sql = new StringBuilder();
        if (filter.state() != null) {
            sql.append(" AND c.estado = ?");
            args.add(filter.state());
        }
        if (filter.analystId() != null) {
            sql.append(" AND c.id_analista = ?");
            args.add(filter.analystId());
        }
        if (filter.from() != null) {
            sql.append(" AND c.fecha_recepcion >= ?");
            args.add(Timestamp.valueOf(filter.from().atStartOfDay()));
        }
        if (filter.to() != null) {
            sql.append(" AND c.fecha_recepcion < ?");
            args.add(Timestamp.valueOf(filter.to().plusDays(1).atStartOfDay()));
        }
        if (filter.query() != null) {
            String escaped = filter.query().trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            String pattern = "%" + escaped + "%";
            sql.append(" AND (LOWER(COALESCE(c.asunto, ' ')) LIKE ? ESCAPE '\\'"
                    + " OR LOWER(p.nombres || ' ' || p.apellidos) LIKE ? ESCAPE '\\'"
                    + " OR LOWER(p.cedula) LIKE ? ESCAPE '\\' OR TO_CHAR(c.id_caso) = ?)");
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(filter.query().trim());
        }
        return sql.toString();
    }

    @Override
    public Detail detail(Scope scope, long caseId) {
        List<Object> args = new ArrayList<>();
        args.add(caseId);
        String filter = scopeFilter(scope, "c", args);
        var cases = jdbc.query(SELECT_CASE + " WHERE c.id_caso = ?" + filter, CASE, args.toArray());
        if (cases.isEmpty()) {
            return null;
        }
        List<Object> requestArgs = new ArrayList<>();
        requestArgs.add(caseId);
        String requestFilter = scopeFilter(scope, "c", requestArgs);
        var requests = jdbc.query("""
                SELECT s.id_solicitud, s.id_participacion, s.estado,
                       COALESCE(a.categoria, 'PROYECTO') categoria,
                       COALESCE(a.nombre, p.nombre, 'Participación') titulo,
                       part.fecha_inicio_participacion, part.fecha_fin_participacion
                FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
                JOIN CERTIFICADOS.CASO_ADMINISTRATIVO c ON c.id_caso = s.id_caso
                    AND c.id_persona_solicitante = s.id_persona
                JOIN CERTIFICADOS.PARTICIPACION part ON part.id_participacion = s.id_participacion
                    AND part.id_persona = s.id_persona
                LEFT JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = part.id_actividad
                LEFT JOIN CERTIFICADOS.PROYECTO_INVESTIGACION p ON p.id_proyecto = part.id_proyecto
                WHERE c.id_caso = ?
                """ + requestFilter + " ORDER BY s.id_participacion", (rs, row) -> new Request(
                rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                localDate(rs, 6), localDate(rs, 7),
                functions(scope, caseId, rs.getLong(2)),
                new JdbcAdministrativeFollowupRepository(jdbc).clarification(scope, caseId, rs.getLong(1))),
                requestArgs.toArray());
        List<Object> summaryArgs = new ArrayList<>();
        summaryArgs.add(caseId);
        String summaryFilter = scopeFilter(scope, "c", summaryArgs);
        String summary = jdbc.queryForObject("SELECT c.observacion FROM CERTIFICADOS.CASO_ADMINISTRATIVO c"
                + " WHERE c.id_caso = ?" + summaryFilter, String.class, summaryArgs.toArray());
        return new Detail(cases.get(0), summary, requests);
    }

    private List<String> functions(Scope scope, long caseId, long participationId) {
        List<Object> args = new ArrayList<>();
        args.add(caseId);
        args.add(participationId);
        String filter = scopeFilter(scope, "c", args);
        return jdbc.queryForList("""
                SELECT f.funcion FROM CERTIFICADOS.PARTICIPACION_FUNCION f
                JOIN CERTIFICADOS.SOLICITUD_CERTIFICADO s ON s.id_participacion = f.id_participacion
                JOIN CERTIFICADOS.CASO_ADMINISTRATIVO c ON c.id_caso = s.id_caso
                    AND c.id_persona_solicitante = s.id_persona
                WHERE c.id_caso = ? AND s.id_participacion = ?
                """ + filter + " ORDER BY f.funcion", String.class, args.toArray());
    }

    @Override
    public Locked lock(Scope scope, long caseId) {
        List<Object> args = new ArrayList<>();
        args.add(caseId);
        String filter = scopeFilter(scope, "c", args);
        var rows = jdbc.query("""
                SELECT c.estado, c.id_analista, c.id_asignador, c.fecha_asignacion, c.fecha_inicio_atencion
                FROM CERTIFICADOS.CASO_ADMINISTRATIVO c WHERE c.id_caso = ?
                """ + filter + " FOR UPDATE", (rs, row) -> new Locked(rs.getString(1),
                nullableLong(rs, 2), nullableLong(rs, 3), time(rs, "fecha_asignacion"),
                time(rs, "fecha_inicio_atencion")), args.toArray());
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public int assign(long caseId, long analystId, long assignerId, LocalDateTime now) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.CASO_ADMINISTRATIVO
                SET id_analista = ?, id_asignador = ?, fecha_asignacion = ?, estado = 'ASIGNADO'
                WHERE id_caso = ? AND estado = 'RECIBIDO' AND id_analista IS NULL AND id_asignador IS NULL
                  AND fecha_asignacion IS NULL AND fecha_inicio_atencion IS NULL
                """, analystId, assignerId, Timestamp.valueOf(now), caseId);
    }

    @Override
    public boolean lockEnabledAnalyst(long analystId) {
        return !jdbc.queryForList("""
                SELECT pr.id_persona FROM CERTIFICADOS.PERSONA_ROL pr
                JOIN CERTIFICADOS.ROL r ON r.id_rol = pr.id_rol
                WHERE pr.id_persona = ? AND r.nombre = 'ANALISTA' FOR UPDATE
                """, Long.class, analystId).isEmpty();
    }

    @Override
    public int start(long caseId, long analystId, LocalDateTime now) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.CASO_ADMINISTRATIVO
                SET fecha_inicio_atencion = ?, estado = 'EN_REVISION'
                WHERE id_caso = ? AND id_analista = ? AND estado = 'ASIGNADO'
                  AND fecha_asignacion IS NOT NULL AND fecha_inicio_atencion IS NULL
                """, Timestamp.valueOf(now), caseId, analystId);
    }

    private static String scopeFilter(Scope scope, String alias, List<Object> args) {
        if (scope.allCases()) {
            return "";
        }
        args.add(scope.personId());
        return " AND " + alias + ".id_analista = ?";
    }

    private static Long nullableLong(ResultSet rs, int column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static LocalDate localDate(ResultSet rs, int column) throws SQLException {
        java.sql.Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static LocalDateTime time(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }
}
