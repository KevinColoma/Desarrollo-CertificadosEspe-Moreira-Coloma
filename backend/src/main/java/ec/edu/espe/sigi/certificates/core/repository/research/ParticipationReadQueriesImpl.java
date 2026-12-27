/**
 * Archivo: ParticipationReadQueriesImpl.java. Modulo: certificados.
 * Ejecuta las proyecciones SQL JDBC del portafolio propio sobre el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.research;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.RelatedProject;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ParticipationReadQueriesImpl implements ParticipationReadQueries {
    private static final String OWNER_ID_PARAM = "ownerId";

    private static final String CATEGORY = "CASE WHEN p.id_proyecto IS NOT NULL THEN 'PROYECTO' ELSE a.categoria END";
    private static final String SUMMARY_COLUMNS = """
            p.id_participacion AS participation_id,
            %s AS category,
            COALESCE(pr.nombre, a.nombre) AS participation_name,
            p.estado AS participation_status,
            CAST(p.fecha_inicio_participacion AS TIMESTAMP) AS start_date,
            CAST(p.fecha_fin_participacion AS TIMESTAMP) AS end_date,
            pr.estado AS project_status
            """.formatted(CATEGORY);
    private static final String PARTICIPATION = " FROM CERTIFICADOS.PARTICIPACION p\n";
    private static final String DIRECT_PROJECT_JOIN = """
            LEFT JOIN CERTIFICADOS.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = p.id_proyecto
            """;
    private static final String ACTIVITY_JOIN = """
            LEFT JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = p.id_actividad
            """;
    private static final String OWNER = " WHERE p.id_persona = :ownerId";
    private static final String PARTICIPATION_ID = " AND p.id_participacion = :participationId";
    private static final String LIST_ACTIVITY_JOINS = """
            LEFT JOIN CERTIFICADOS.LIBRO l ON l.id_actividad = a.id_actividad AND a.categoria = 'LIBRO'
            LEFT JOIN CERTIFICADOS.PUBLICACION u ON u.id_actividad = a.id_actividad AND a.categoria = 'PUBLICACION'
            """;

    private static final String DETAIL = "SELECT " + SUMMARY_COLUMNS + """
            , p.observacion AS participation_observation,
            pr.id_proyecto AS project_id, pr.codigo AS project_code, pr.nombre AS project_name,
            CAST(pr.fecha_inicio AS TIMESTAMP) AS project_start,
            CAST(pr.fecha_fin AS TIMESTAMP) AS project_end,
            CAST(pr.fecha_liquidacion AS TIMESTAMP) AS settlement_date,
            pr.observacion_estado AS status_observation,
            a.id_actividad AS activity_id, a.nombre AS activity_name, a.descripcion AS activity_description,
            COALESCE(l.id_libro, u.id_publicacion, g.id_grupo, r.id_red) AS category_detail_id,
            l.isbn AS isbn, l.editorial AS publisher, l.edicion AS edition, l.idioma AS book_language,
            CAST(l.fecha_publicacion AS TIMESTAMP) AS book_date,
            u.doi AS doi, u.revista AS journal, CAST(u.fecha_publicacion AS TIMESTAMP) AS publication_date,
            u.sjr AS sjr, u.cuartil AS quartile, u.h_index AS h_index, u.issn AS issn,
            g.codigo AS group_code, g.estado_institucional AS group_status,
            r.alcance AS network_scope, r.estado_institucional AS network_status
            """ + PARTICIPATION + DIRECT_PROJECT_JOIN + ACTIVITY_JOIN + """
            LEFT JOIN CERTIFICADOS.LIBRO l ON l.id_actividad = a.id_actividad AND a.categoria = 'LIBRO'
            LEFT JOIN CERTIFICADOS.PUBLICACION u ON u.id_actividad = a.id_actividad AND a.categoria = 'PUBLICACION'
            LEFT JOIN CERTIFICADOS.GRUPO_INVESTIGACION g ON g.id_actividad = a.id_actividad AND a.categoria = 'GRUPO'
            LEFT JOIN CERTIFICADOS.RED_INVESTIGACION r ON r.id_actividad = a.id_actividad AND a.categoria = 'RED'
            """ + OWNER + PARTICIPATION_ID;

    private static final String FUNCTIONS = """
            SELECT f.id_participacion AS participation_id, f.funcion AS function_name,
                   f.descripcion AS function_description
            """ + PARTICIPATION + """
            JOIN CERTIFICADOS.PARTICIPACION_FUNCION f ON f.id_participacion = p.id_participacion
            """ + OWNER + """
             AND p.id_participacion IN (:participationIds)
            ORDER BY f.id_participacion, f.funcion
            """;

    private static final String RELATED_PROJECTS = """
            SELECT pr.id_proyecto AS project_id, pr.codigo AS project_code, pr.nombre AS project_name,
                   pr.estado AS project_status, ap.observacion AS link_observation
            """ + PARTICIPATION + """
            JOIN CERTIFICADOS.ACTIVIDAD_PROYECTO ap ON ap.id_actividad = p.id_actividad
            JOIN CERTIFICADOS.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = ap.id_proyecto
            """ + OWNER + PARTICIPATION_ID + "\nORDER BY pr.nombre, pr.id_proyecto";

    private final NamedParameterJdbcTemplate jdbc;
    private final ParticipationRowMapper mapper;

    public ParticipationReadQueriesImpl(NamedParameterJdbcTemplate jdbc, ParticipationRowMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public List<ParticipationRows.Summary> findPage(long ownerId, ParticipationSearch search) {
        String sql = "SELECT " + SUMMARY_COLUMNS + PARTICIPATION + DIRECT_PROJECT_JOIN + ACTIVITY_JOIN
                + LIST_ACTIVITY_JOINS + filters(search) + orderBy(search)
                + " OFFSET :rowOffset ROWS FETCH NEXT :pageSize ROWS ONLY";
        var params = parameters(ownerId, search)
                .addValue("rowOffset", search.offset())
                .addValue("pageSize", search.size());
        return jdbc.query(sql, params, (row, index) -> mapper.summary(row));
    }

    @Override
    public long count(long ownerId, ParticipationSearch search) {
        String sql = "SELECT COUNT(*) AS total_count" + PARTICIPATION + DIRECT_PROJECT_JOIN + ACTIVITY_JOIN
                + LIST_ACTIVITY_JOINS + filters(search);
        Long total = jdbc.queryForObject(sql, parameters(ownerId, search), Long.class);
        return total == null ? 0 : total;
    }

    @Override
    public Optional<ParticipationRows.Detail> findDetail(long ownerId, long participationId) {
        var params = new MapSqlParameterSource()
                .addValue(OWNER_ID_PARAM, ownerId)
                .addValue("participationId", participationId);
        return jdbc.query(DETAIL, params, (row, index) -> mapper.detail(row)).stream().findFirst();
    }

    @Override
    public List<ParticipationRows.Function> findFunctions(long ownerId, List<Long> participationIds) {
        if (participationIds.isEmpty()) {
            return List.of();
        }
        var params = new MapSqlParameterSource()
                .addValue(OWNER_ID_PARAM, ownerId)
                .addValue("participationIds", participationIds);
        return jdbc.query(FUNCTIONS, params, (row, index) -> mapper.function(row));
    }

    @Override
    public List<RelatedProject> findRelatedProjects(long ownerId, long participationId) {
        var params = new MapSqlParameterSource()
                .addValue(OWNER_ID_PARAM, ownerId)
                .addValue("participationId", participationId);
        return jdbc.query(RELATED_PROJECTS, params, (row, index) -> mapper.relatedProject(row));
    }

    private static String filters(ParticipationSearch search) {
        String filters = OWNER;
        if (search.category() != null) {
            filters += " AND " + CATEGORY + " = :category";
        }
        if (search.status() != null) {
            filters += " AND p.estado = :status";
        }
        if (search.query() != null) {
            filters += " AND LOWER(COALESCE(pr.nombre, a.nombre)) LIKE :query ESCAPE '\\'";
        }
        if (search.year() != null) {
            filters += " AND TO_CHAR(COALESCE(p.fecha_inicio_participacion, pr.fecha_inicio,"
                    + " l.fecha_publicacion, u.fecha_publicacion), 'YYYY') = :year";
        }
        return filters;
    }

    private static String orderBy(ParticipationSearch search) {
        String direction = " " + search.direction().name();
        return "\nORDER BY " + switch (search.sortField()) {
            case START_DATE -> "p.fecha_inicio_participacion" + direction + " NULLS LAST, p.id_participacion ASC";
            case NAME -> "participation_name" + direction + ", p.id_participacion ASC";
            case PARTICIPATION_ID -> "p.id_participacion" + direction;
        };
    }

    private static MapSqlParameterSource parameters(long ownerId, ParticipationSearch search) {
        var params = new MapSqlParameterSource().addValue(OWNER_ID_PARAM, ownerId);
        if (search.category() != null) {
            params.addValue("category", search.category().name());
        }
        if (search.status() != null) {
            params.addValue("status", search.status().name());
        }
        if (search.query() != null) {
            String escaped = search.query().trim().toLowerCase(java.util.Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            params.addValue("query", "%" + escaped + "%");
        }
        if (search.year() != null) {
            params.addValue("year", String.valueOf(search.year()));
        }
        return params;
    }
}
