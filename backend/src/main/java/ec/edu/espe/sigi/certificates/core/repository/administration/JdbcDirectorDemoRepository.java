/**
 * Archivo: JdbcDirectorDemoRepository.java. Modulo: certificados.
 * Consultas e indicadores de la Direccion de Investigacion sobre el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

public final class JdbcDirectorDemoRepository implements DirectorDemoRepository {
    private final JdbcTemplate jdbc;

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

    public JdbcDirectorDemoRepository(DataSource source) {
        jdbc = new JdbcTemplate(source);
    }

    @Override
    public Dashboard dashboard() {
        var totals = jdbc.queryForObject("""
                SELECT COUNT(*),
                       COALESCE(SUM(CASE WHEN estado IN ('CERRADO', 'LIQUIDADO') THEN 1 ELSE 0 END), 0),
                       COALESCE(SUM(CASE WHEN estado = 'EN_EJECUCION' THEN 1 ELSE 0 END), 0)
                FROM CERTIFICADOS.PROYECTO_INVESTIGACION
                """, (rs, row) -> new long[]{rs.getLong(1), rs.getLong(2), rs.getLong(3)});
        var departments = jdbc.query("""
                SELECT COALESCE(d.departamento, 'Sin departamento'), COUNT(*)
                FROM CERTIFICADOS.PROYECTO_INVESTIGACION p
                LEFT JOIN CERTIFICADOS.PROYECTO_DEPARTAMENTO d ON d.id_proyecto = p.id_proyecto
                GROUP BY COALESCE(d.departamento, 'Sin departamento') ORDER BY 1
                """, (rs, row) -> new Department(rs.getString(1), rs.getLong(2)));
        long books = count("CERTIFICADOS.LIBRO");
        long booksWithIsbn = scalar("SELECT COUNT(*) FROM CERTIFICADOS.LIBRO"
                + " WHERE isbn IS NOT NULL AND TRIM(isbn) <> ' '");
        long publications = count("CERTIFICADOS.PUBLICACION");
        long publicationsWithDoi = scalar("SELECT COUNT(*) FROM CERTIFICADOS.PUBLICACION"
                + " WHERE doi IS NOT NULL AND TRIM(doi) <> ' '");
        long publicationsQ12 = scalar("SELECT COUNT(*) FROM CERTIFICADOS.PUBLICACION"
                + " WHERE UPPER(TRIM(cuartil)) IN ('Q1', 'Q2')");
        long groups = count("CERTIFICADOS.GRUPO_INVESTIGACION");
        long activeGroups = scalar("SELECT COUNT(*) FROM CERTIFICADOS.GRUPO_INVESTIGACION"
                + " WHERE UPPER(TRIM(estado_institucional)) = 'ACTIVO'");
        long networks = count("CERTIFICADOS.RED_INVESTIGACION");
        long activeNetworks = scalar("SELECT COUNT(*) FROM CERTIFICADOS.RED_INVESTIGACION"
                + " WHERE UPPER(TRIM(estado_institucional)) = 'ACTIVA'");
        long internationalNetworks = scalar("SELECT COUNT(*) FROM CERTIFICADOS.RED_INVESTIGACION"
                + " WHERE UPPER(TRIM(alcance)) = 'INTERNACIONAL'");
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
        for (var name : productionDepartments()) {
            long projects = scalar("SELECT COUNT(*) FROM CERTIFICADOS.PROYECTO_DEPARTAMENTO WHERE departamento = ?", name);
            long b = distinctActivities("LIBRO", name);
            long p = distinctActivities("PUBLICACION", name);
            long g = distinctActivities("GRUPO", name);
            long r = distinctActivities("RED", name);
            production.add(new DepartmentProduction(name, projects, b, p, g, r, projects + b + p + g + r));
        }
        var years = jdbc.query("""
                SELECT TO_NUMBER(TO_CHAR(fecha_publicacion, 'YYYY')), COUNT(*)
                FROM CERTIFICADOS.PUBLICACION WHERE fecha_publicacion IS NOT NULL
                GROUP BY TO_NUMBER(TO_CHAR(fecha_publicacion, 'YYYY')) ORDER BY 1
                """, (rs, row) -> new PublicationYear(rs.getInt(1), rs.getLong(2)));
        var quartiles = new LinkedHashMap<String, Long>();
        jdbc.query("""
                SELECT COALESCE(UPPER(TRIM(cuartil)), 'NO REGISTRADO'), COUNT(*)
                FROM CERTIFICADOS.PUBLICACION GROUP BY COALESCE(UPPER(TRIM(cuartil)), 'NO REGISTRADO')
                """, rs -> {
            String label = rs.getString(1);
            quartiles.put("NO REGISTRADO".equals(label) ? "No registrado" : label, rs.getLong(2));
        });
        var quartileList = quartiles.entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> quartileOrder(entry.getKey())))
                .map(entry -> new QuartileCount(entry.getKey(), entry.getValue())).toList();
        return new Dashboard(totals[0], totals[1], totals[2], departments, categories, production, years, quartileList);
    }

    @Override
    public List<Pending> pending(int page, int size) {
        return jdbc.query("""
                SELECT c.id_caso, s.id_solicitud, r.id_revision, p.nombres || ' ' || p.apellidos,
                       COALESCE(a.nombre, pr.nombre, 'Participación'),
                       analyst.nombres || ' ' || analyst.apellidos, r.fecha_revision
                """ + PENDING + " ORDER BY r.fecha_revision, s.id_solicitud OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> new Pending(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getTimestamp(7).toLocalDateTime()),
                (long) page * size, size);
    }

    @Override
    public long pendingCount() {
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + PENDING, Long.class);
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

    private long distinctActivities(String category, String department) {
        return scalar("""
                SELECT COUNT(DISTINCT a.id_actividad) FROM CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a
                JOIN CERTIFICADOS.PARTICIPACION p ON p.id_actividad = a.id_actividad
                JOIN CERTIFICADOS.PERSONA per ON per.id_persona = p.id_persona
                WHERE a.categoria = ? AND per.departamento = ?
                """, category, department);
    }

    private static int quartileOrder(String quartile) {
        if (quartile != null && quartile.length() == 2 && quartile.charAt(0) == 'Q'
                && Character.isDigit(quartile.charAt(1))) {
            return quartile.charAt(1) - '0';
        }
        return 99;
    }
}
