/**
 * Archivo: JdbcDirectorDemoRepository.java. Modulo: certificados.
 * Consultas e indicadores de la Direccion de Investigacion sobre el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

public final class JdbcDirectorDemoRepository implements DirectorDemoRepository {
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

    private final JdbcTemplate jdbc;
    private final Clock clock;

    private static final String PENDING = """
            FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
            JOIN CERTIFICADOS.CASO_ADMINISTRATIVO c ON c.id_caso = s.id_caso
                AND c.id_persona_solicitante = s.id_persona
            JOIN CERTIFICADOS.PARTICIPACION part ON part.id_participacion = s.id_participacion
                AND part.id_persona = s.id_persona
            JOIN CERTIFICADOS.PERSONA p ON p.id_persona = s.id_persona
            JOIN CERTIFICADOS.PERSONA analyst ON analyst.id_persona = c.id_analista
            JOIN CERTIFICADOS.REVISION_ADMINISTRATIVA r ON r.id_solicitud = s.id_solicitud
            LEFT JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = part.id_actividad
            LEFT JOIN CERTIFICADOS.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = part.id_proyecto
            WHERE s.estado = 'APROBADA' AND c.estado = 'EN_REVISION' AND r.resolucion = 'EMITIR'
              AND NOT EXISTS (SELECT 1 FROM CERTIFICADOS.REVISION_ADMINISTRATIVA newer
                              WHERE newer.id_solicitud = s.id_solicitud AND newer.id_revision > r.id_revision)
              AND NOT EXISTS (SELECT 1 FROM CERTIFICADOS.CERTIFICADO cert WHERE cert.id_solicitud = s.id_solicitud)
            """;

    @Autowired
    public JdbcDirectorDemoRepository(DataSource source) {
        this(new JdbcTemplate(source), Clock.system(ZONE));
    }

    JdbcDirectorDemoRepository(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Dashboard dashboard(Integer year, String department) {
        List<Object> projectArgs = new ArrayList<>();
        String projectFilter = projectFilter(year, department, projectArgs);
        // Filtro armado solo con fragmentos constantes; los valores del usuario van enlazados como parametros JDBC.
        // nosemgrep: java.spring.security.audit.spring-sqli.spring-sqli
        var totals = jdbc.queryForObject("""
                SELECT COUNT(*),
                       COALESCE(SUM(CASE WHEN p.estado IN ('CERRADO', 'LIQUIDADO') THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN p.estado = 'EN_EJECUCION' THEN 1 ELSE 0 END), 0)
                FROM CERTIFICADOS.PROYECTO_INVESTIGACION p
                WHERE 1 = 1""" + projectFilter,
                (rs, row) -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3)}, projectArgs.toArray());
        if (totals == null) {
            totals = new long[]{0, 0, 0};
        }
        // La distribucion por departamento siempre es global: sirve de navegacion para filtrar.
        var departments = jdbc.query("""
                SELECT COALESCE(d.departamento, 'Sin departamento'), COUNT(*)
                FROM CERTIFICADOS.PROYECTO_INVESTIGACION p
                LEFT JOIN CERTIFICADOS.PROYECTO_DEPARTAMENTO d ON d.id_proyecto = p.id_proyecto
                GROUP BY COALESCE(d.departamento, 'Sin departamento') ORDER BY 1
                """, (rs, row) -> new Department(rs.getString(1), rs.getLong(2)));
        long books = countActivity("LIBRO", "LIBRO", null, year, department);
        long booksWithIsbn = countActivity("LIBRO", "LIBRO",
                "x.isbn IS NOT NULL AND TRIM(x.isbn) <> ' '", year, department);
        long publications = countActivity("PUBLICACION", "PUBLICACION", null, year, department);
        long publicationsWithDoi = countActivity("PUBLICACION", "PUBLICACION",
                "x.doi IS NOT NULL AND TRIM(x.doi) <> ' '", year, department);
        long publicationsWithQuartile = countActivity("PUBLICACION", "PUBLICACION",
                "x.cuartil IS NOT NULL AND TRIM(x.cuartil) <> ' '", year, department);
        long publicationsQ12 = countActivity("PUBLICACION", "PUBLICACION",
                "UPPER(TRIM(x.cuartil)) IN ('Q1', 'Q2')", year, department);
        long groups = countActivity("GRUPO", "GRUPO_INVESTIGACION", null, year, department);
        long activeGroups = countActivity("GRUPO", "GRUPO_INVESTIGACION",
                "UPPER(TRIM(x.estado_institucional)) = 'ACTIVO'", year, department);
        long networks = countActivity("RED", "RED_INVESTIGACION", null, year, department);
        long activeNetworks = countActivity("RED", "RED_INVESTIGACION",
                "UPPER(TRIM(x.estado_institucional)) = 'ACTIVA'", year, department);
        long internationalNetworks = countActivity("RED", "RED_INVESTIGACION",
                "UPPER(TRIM(x.alcance)) = 'INTERNACIONAL'", year, department);
        var categories = List.of(
                new CategoryKpi("PROYECTOS", "Proyectos de investigación", totals[0],
                        List.of(new Metric("En ejecución", totals[2]), new Metric("Finalizados", totals[1]))),
                new CategoryKpi("LIBROS", "Libros", books,
                        List.of(new Metric("Con ISBN", booksWithIsbn), new Metric("Sin ISBN", books - booksWithIsbn))),
                new CategoryKpi("PUBLICACIONES", "Publicaciones (artículos)", publications,
                        List.of(new Metric("En Q1–Q2", publicationsQ12), new Metric("Con DOI", publicationsWithDoi))),
                new CategoryKpi("GRUPOS", "Grupos de investigación", groups,
                        List.of(new Metric("Activos", activeGroups), new Metric("Inactivos", groups - activeGroups))),
                new CategoryKpi("REDES", "Redes de investigación", networks,
                        List.of(new Metric("Activas", activeNetworks), new Metric("Internacionales", internationalNetworks)))
        );
        var production = new ArrayList<DepartmentProduction>();
        var productionNames = new ArrayList<>(productionDepartments());
        if (UNASSIGNED_DEPARTMENT.equals(department) && !productionNames.contains(UNASSIGNED_DEPARTMENT)) {
            productionNames.add(UNASSIGNED_DEPARTMENT);
        }
        for (var name : productionNames) {
            if (department != null && !department.equals(name)) {
                continue;
            }
            long projects = departmentProjects(name, year);
            long b = distinctActivities("LIBRO", name, year);
            long p = distinctActivities("PUBLICACION", name, year);
            long g = distinctActivities("GRUPO", name, year);
            long r = distinctActivities("RED", name, year);
            production.add(new DepartmentProduction(name, projects, b, p, g, r, projects + b + p + g + r));
        }
        List<Object> yearArgs = new ArrayList<>();
        String departmentJoin = departmentActivityFilter(department, yearArgs);
        String yearsSql = "SELECT TO_NUMBER(TO_CHAR(pu.fecha_publicacion, 'YYYY')), COUNT(*)"
                + " FROM CERTIFICADOS.PUBLICACION pu"
                + " JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = pu.id_actividad"
                + " WHERE pu.fecha_publicacion IS NOT NULL" + departmentJoin
                + " GROUP BY TO_NUMBER(TO_CHAR(pu.fecha_publicacion, 'YYYY')) ORDER BY 1";
        // Filtro armado solo con fragmentos constantes; los valores del usuario van enlazados como parametros JDBC.
        // nosemgrep: java.spring.security.audit.spring-sqli.spring-sqli
        var years = jdbc.query(yearsSql,
                (rs, row) -> new PublicationYear(rs.getInt(1), rs.getLong(2)), yearArgs.toArray());
        List<Object> projectYearArgs = new ArrayList<>();
        String projectDepartmentFilter = projectDepartmentFilter(department, projectYearArgs);
        String projectsByYearSql = "SELECT TO_NUMBER(TO_CHAR(p.fecha_inicio, 'YYYY')), COUNT(*)"
                + " FROM CERTIFICADOS.PROYECTO_INVESTIGACION p"
                + " WHERE p.fecha_inicio IS NOT NULL" + projectDepartmentFilter
                + " GROUP BY TO_NUMBER(TO_CHAR(p.fecha_inicio, 'YYYY')) ORDER BY 1";
        // Filtro armado solo con fragmentos constantes; los valores del usuario van enlazados como parametros JDBC.
        // nosemgrep: java.spring.security.audit.spring-sqli.spring-sqli
        var projectsByYear = jdbc.query(projectsByYearSql,
                (rs, row) -> new YearCount(rs.getInt(1), rs.getLong(2)), projectYearArgs.toArray());
        List<Object> quartileArgs = new ArrayList<>();
        StringBuilder quartileSql = new StringBuilder("""
                SELECT COALESCE(UPPER(TRIM(pu.cuartil)), 'NO REGISTRADO'), COUNT(*)
                FROM CERTIFICADOS.PUBLICACION pu
                JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = pu.id_actividad
                WHERE 1 = 1""");
        if (year != null) {
            quartileSql.append(" AND TO_CHAR(pu.fecha_publicacion, 'YYYY') = ?");
            quartileArgs.add(String.valueOf(year));
        }
        quartileSql.append(departmentActivityFilter(department, quartileArgs));
        quartileSql.append(" GROUP BY COALESCE(UPPER(TRIM(pu.cuartil)), 'NO REGISTRADO')");
        var quartiles = new LinkedHashMap<String, Long>();
        jdbc.query(quartileSql.toString(), rs -> {
            String label = rs.getString(1);
            quartiles.put("NO REGISTRADO".equals(label) ? "No registrado" : label, rs.getLong(2));
        }, quartileArgs.toArray());
        var quartileList = quartiles.entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> quartileOrder(entry.getKey())))
                .map(entry -> new QuartileCount(entry.getKey(), entry.getValue())).toList();
        var caseCounts = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN estado = 'RECIBIDO' THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN estado = 'ASIGNADO' THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN estado = 'EN_REVISION' THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN estado = 'CERRADO' THEN 1 ELSE 0 END), 0)
                FROM CERTIFICADOS.CASO_ADMINISTRATIVO
                """, (rs, row) -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)});
        if (caseCounts == null) {
            caseCounts = new long[]{0, 0, 0, 0};
        }
        long openCases = caseCounts[0] + caseCounts[1] + caseCounts[2];
        var operational = new Operational(pendingCount(), caseCounts[0], caseCounts[1], caseCounts[2], openCases,
                caseCounts[3], count("CERTIFICADO"), count("CERTIFICADO_GRUPAL"));
        long projectsWithDepartment = department == null ? projectsWithDepartment(year)
                : UNASSIGNED_DEPARTMENT.equals(department) ? 0 : totals[0];
        var quality = new Quality(booksWithIsbn, publicationsWithDoi, publicationsWithQuartile,
                projectsWithDepartment, books, publications, totals[0]);
        return new Dashboard(LocalDateTime.ofInstant(clock.instant(), ZONE), totals[0], totals[1], totals[2],
                departments, categories, production, years, quartileList, projectsByYear, operational, quality);
    }

    @Override
    public List<Pending> pending(int page, int size, PendingFilter filter) {
        List<Object> args = new ArrayList<>();
        String filterSql = pendingFilter(filter, args);
        args.add((long) page * size);
        args.add(size);
        return jdbc.query("""
                SELECT c.id_caso, s.id_solicitud, r.id_revision, p.nombres || ' ' || p.apellidos,
                       COALESCE(a.nombre, pr.nombre, 'Participación'),
                       analyst.nombres || ' ' || analyst.apellidos, r.fecha_revision
                """ + PENDING + filterSql
                + " ORDER BY r.fecha_revision, s.id_solicitud OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> new Pending(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getTimestamp(7).toLocalDateTime()),
                args.toArray());
    }

    @Override
    public long pendingCount() {
        return pendingCount(null);
    }

    @Override
    public long pendingCount(PendingFilter filter) {
        List<Object> args = new ArrayList<>();
        String sql = "SELECT COUNT(*)" + PENDING + pendingFilter(filter, args);
        Long total = jdbc.queryForObject(sql, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    @Override
    public boolean lockDirector(long actor) {
        return !jdbc.queryForList("""
                SELECT pr.id_persona FROM CERTIFICADOS.PERSONA_ROL pr
                JOIN CERTIFICADOS.ROL r ON r.id_rol = pr.id_rol
                WHERE pr.id_persona = ? AND r.nombre = 'DIRECTOR_INVESTIGACION' FOR UPDATE
                """, Long.class, actor).isEmpty();
    }

    @Override
    public Signature signature(long requestId) {
        var rows = jdbc.query("""
                SELECT s.id_caso, s.id_solicitud, d.id_revision, d.actor_id, d.confirmed_at,
                       cert.id_certificado, cert.identificador
                FROM CERTIFICADOS.CONFIRMACION_FIRMA d
                JOIN CERTIFICADOS.SOLICITUD_CERTIFICADO s ON s.id_solicitud = d.id_solicitud
                JOIN CERTIFICADOS.CERTIFICADO cert ON cert.id_certificado = d.id_certificado
                    AND cert.id_solicitud = s.id_solicitud
                WHERE s.id_solicitud = ?
                """, (rs, row) -> new Signature(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
                rs.getTimestamp(5).toLocalDateTime(), rs.getLong(6), rs.getString(7)), requestId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public void insertSignature(long requestId, long reviewId, long actor, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO CERTIFICADOS.CONFIRMACION_FIRMA
                    (id_solicitud, id_revision, actor_id, confirmed_at, id_certificado)
                SELECT id_solicitud, ?, ?, ?, id_certificado FROM CERTIFICADOS.CERTIFICADO WHERE id_solicitud = ?
                """, reviewId, actor, Timestamp.valueOf(now), requestId);
    }

    private long count(String table) {
        return scalar("SELECT COUNT(*) FROM " + table);
    }

    private long scalar(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private long scalarWith(String sql, List<Object> args) {
        Long value = jdbc.queryForObject(sql, Long.class, args.toArray());
        return value == null ? 0 : value;
    }

    private static String projectFilter(Integer year, String department, List<Object> args) {
        StringBuilder filter = new StringBuilder();
        if (year != null) {
            filter.append(" AND TO_CHAR(p.fecha_inicio, 'YYYY') = ?");
            args.add(String.valueOf(year));
        }
        filter.append(projectDepartmentFilter(department, args));
        return filter.toString();
    }

    private static final String UNASSIGNED_DEPARTMENT = "Sin departamento";

    private static String projectDepartmentFilter(String department, List<Object> args) {
        if (department == null) {
            return "";
        }
        if (UNASSIGNED_DEPARTMENT.equals(department)) {
            return " AND NOT EXISTS (SELECT 1 FROM CERTIFICADOS.PROYECTO_DEPARTAMENTO pd"
                    + " WHERE pd.id_proyecto = p.id_proyecto)";
        }
        args.add(department);
        return " AND EXISTS (SELECT 1 FROM CERTIFICADOS.PROYECTO_DEPARTAMENTO pd"
                + " WHERE pd.id_proyecto = p.id_proyecto AND pd.departamento = ?)";
    }

    private static String activityScope(String category, String table, Integer year, String department,
                                        List<Object> args) {
        StringBuilder sql = new StringBuilder(" FROM CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a");
        if (table != null) {
            sql.append(" JOIN CERTIFICADOS.").append(table).append(" x ON x.id_actividad = a.id_actividad");
        }
        sql.append(" WHERE a.categoria = ?");
        args.add(category);
        if (year != null && ("LIBRO".equals(category) || "PUBLICACION".equals(category))) {
            sql.append(" AND TO_CHAR(x.fecha_publicacion, 'YYYY') = ?");
            args.add(String.valueOf(year));
        }
        sql.append(departmentActivityFilter(department, args));
        return sql.toString();
    }

    private static String departmentActivityFilter(String department, List<Object> args) {
        if (department == null) {
            return "";
        }
        if (UNASSIGNED_DEPARTMENT.equals(department)) {
            return " AND EXISTS (SELECT 1 FROM CERTIFICADOS.PARTICIPACION pa"
                    + " JOIN CERTIFICADOS.PERSONA per ON per.id_persona = pa.id_persona"
                    + " WHERE pa.id_actividad = a.id_actividad"
                    + " AND (per.departamento IS NULL OR LENGTH(TRIM(per.departamento)) = 0))";
        }
        args.add(department);
        return " AND EXISTS (SELECT 1 FROM CERTIFICADOS.PARTICIPACION pa"
                + " JOIN CERTIFICADOS.PERSONA per ON per.id_persona = pa.id_persona"
                + " WHERE pa.id_actividad = a.id_actividad AND per.departamento = ?)";
    }

    private long countActivity(String category, String table, String extraCondition, Integer year, String department) {
        List<Object> args = new ArrayList<>();
        String sql = "SELECT COUNT(DISTINCT a.id_actividad)" + activityScope(category, table, year, department, args)
                + (extraCondition == null ? "" : " AND " + extraCondition);
        return scalarWith(sql, args);
    }

    private long departmentProjects(String department, Integer year) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder();
        if (UNASSIGNED_DEPARTMENT.equals(department)) {
            sql.append("SELECT COUNT(*) FROM CERTIFICADOS.PROYECTO_INVESTIGACION p"
                    + " WHERE NOT EXISTS (SELECT 1 FROM CERTIFICADOS.PROYECTO_DEPARTAMENTO pd"
                    + " WHERE pd.id_proyecto = p.id_proyecto)");
        } else {
            sql.append("SELECT COUNT(*) FROM CERTIFICADOS.PROYECTO_INVESTIGACION p"
                    + " JOIN CERTIFICADOS.PROYECTO_DEPARTAMENTO pd ON pd.id_proyecto = p.id_proyecto"
                    + " WHERE pd.departamento = ?");
            args.add(department);
        }
        if (year != null) {
            sql.append(" AND TO_CHAR(p.fecha_inicio, 'YYYY') = ?");
            args.add(String.valueOf(year));
        }
        return scalarWith(sql.toString(), args);
    }

    private long projectsWithDepartment(Integer year) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(DISTINCT p.id_proyecto)"
                + " FROM CERTIFICADOS.PROYECTO_INVESTIGACION p"
                + " JOIN CERTIFICADOS.PROYECTO_DEPARTAMENTO pd ON pd.id_proyecto = p.id_proyecto WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (year != null) {
            sql.append(" AND TO_CHAR(p.fecha_inicio, 'YYYY') = ?");
            args.add(String.valueOf(year));
        }
        return scalarWith(sql.toString(), args);
    }

    private List<String> productionDepartments() {
        return jdbc.queryForList("""
                SELECT d FROM (
                  SELECT departamento AS d FROM CERTIFICADOS.PROYECTO_DEPARTAMENTO
                  UNION ALL
                  SELECT per.departamento AS d FROM CERTIFICADOS.PARTICIPACION p
                  JOIN CERTIFICADOS.PERSONA per ON per.id_persona = p.id_persona
                  WHERE per.departamento IS NOT NULL
                ) x WHERE d IS NOT NULL GROUP BY d ORDER BY d
                """, String.class);
    }

    private long distinctActivities(String category, String department, Integer year) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT COUNT(DISTINCT a.id_actividad)"
                + " FROM CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a"
                + " JOIN CERTIFICADOS.PARTICIPACION p ON p.id_actividad = a.id_actividad"
                + " JOIN CERTIFICADOS.PERSONA per ON per.id_persona = p.id_persona");
        boolean dated = "LIBRO".equals(category) || "PUBLICACION".equals(category);
        if (dated) {
            sql.append(" JOIN CERTIFICADOS.").append(category).append(" x ON x.id_actividad = a.id_actividad");
        }
        if (UNASSIGNED_DEPARTMENT.equals(department)) {
            sql.append(" WHERE a.categoria = ? AND (per.departamento IS NULL"
                    + " OR LENGTH(TRIM(per.departamento)) = 0)");
            args.add(category);
        } else {
            sql.append(" WHERE a.categoria = ? AND per.departamento = ?");
            args.add(category);
            args.add(department);
        }
        if (dated && year != null) {
            sql.append(" AND TO_CHAR(x.fecha_publicacion, 'YYYY') = ?");
            args.add(String.valueOf(year));
        }
        return scalarWith(sql.toString(), args);
    }

    private static String pendingFilter(PendingFilter filter, List<Object> args) {
        if (filter == null) {
            return "";
        }
        StringBuilder sql = new StringBuilder();
        if (filter.from() != null) {
            sql.append(" AND r.fecha_revision >= ?");
            args.add(Timestamp.valueOf(filter.from().atStartOfDay()));
        }
        if (filter.to() != null) {
            sql.append(" AND r.fecha_revision < ?");
            args.add(Timestamp.valueOf(filter.to().plusDays(1).atStartOfDay()));
        }
        if (filter.query() != null) {
            String pattern = likePattern(filter.query());
            sql.append(" AND (LOWER(COALESCE(a.nombre, pr.nombre, 'Participación')) LIKE ? ESCAPE '\\'"
                    + " OR LOWER(p.nombres || ' ' || p.apellidos) LIKE ? ESCAPE '\\'"
                    + " OR LOWER(analyst.nombres || ' ' || analyst.apellidos) LIKE ? ESCAPE '\\'"
                    + " OR TO_CHAR(s.id_solicitud) = ? OR TO_CHAR(c.id_caso) = ?)");
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(filter.query().trim());
            args.add(filter.query().trim());
        }
        return sql.toString();
    }

    private static String likePattern(String value) {
        String escaped = value.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static int quartileOrder(String quartile) {
        if (quartile != null && quartile.length() == 2 && quartile.charAt(0) == 'Q'
                && Character.isDigit(quartile.charAt(1))) {
            return quartile.charAt(1) - '0';
        }
        return 99;
    }
}
