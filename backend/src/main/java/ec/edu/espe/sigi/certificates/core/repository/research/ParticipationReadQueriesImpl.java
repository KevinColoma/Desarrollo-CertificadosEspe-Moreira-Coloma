/**
 * Archivo: ParticipationReadQueriesImpl.java. Modulo: certificados.
 * Ejecuta las proyecciones SQL de Oracle para el portafolio propio.
 */
package ec.edu.espe.sigi.certificates.core.repository.research;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.RelatedProject;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.springframework.beans.factory.annotation.Autowired;
import org.hibernate.Session;
import org.hibernate.query.NativeQuery;
import org.hibernate.type.StandardBasicTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Objects;

public class ParticipationReadQueriesImpl implements ParticipationReadQueries {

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
    private static final String PARTICIPATION = " FROM TESIS_ESPE.PARTICIPACION p\n";
    private static final String DIRECT_PROJECT_JOIN = """
            LEFT JOIN TESIS_ESPE.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = p.id_proyecto
            """;
    private static final String ACTIVITY_JOIN = """
            LEFT JOIN TESIS_ESPE.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = p.id_actividad
            """;
    private static final String OWNER = " WHERE p.id_persona = :ownerId";
    private static final String PARTICIPATION_ID = " AND p.id_participacion = :participationId";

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
            LEFT JOIN TESIS_ESPE.LIBRO l ON l.id_actividad = a.id_actividad AND a.categoria = 'LIBRO'
            LEFT JOIN TESIS_ESPE.PUBLICACION u ON u.id_actividad = a.id_actividad AND a.categoria = 'PUBLICACION'
            LEFT JOIN TESIS_ESPE.GRUPO_INVESTIGACION g ON g.id_actividad = a.id_actividad AND a.categoria = 'GRUPO'
            LEFT JOIN TESIS_ESPE.RED_INVESTIGACION r ON r.id_actividad = a.id_actividad AND a.categoria = 'RED'
            """ + OWNER + PARTICIPATION_ID;

    private static final String FUNCTIONS = """
            SELECT f.id_participacion AS participation_id, f.funcion AS function_name,
                   f.descripcion AS function_description
            """ + PARTICIPATION + """
            JOIN TESIS_ESPE.PARTICIPACION_FUNCION f ON f.id_participacion = p.id_participacion
            """ + OWNER + """
             AND p.id_participacion IN (:participationIds)
            ORDER BY f.id_participacion, f.funcion
            """;

    private static final String RELATED_PROJECTS = """
            SELECT pr.id_proyecto AS project_id, pr.codigo AS project_code, pr.nombre AS project_name,
                   pr.estado AS project_status, ap.observacion AS link_observation
            """ + PARTICIPATION + """
            JOIN TESIS_ESPE.ACTIVIDAD_PROYECTO ap ON ap.id_actividad = p.id_actividad
            JOIN TESIS_ESPE.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = ap.id_proyecto
            """ + OWNER + PARTICIPATION_ID + "\nORDER BY pr.nombre, pr.id_proyecto";

    private final EntityManager entityManager;
    private final ParticipationRowMapper mapper;
    private final ParticipationReadSchema schema;

    @Autowired
    public ParticipationReadQueriesImpl(EntityManager entityManager, ParticipationRowMapper mapper) {
        this(entityManager, mapper, ParticipationReadSchema.HISTORICAL);
    }

    public ParticipationReadQueriesImpl(EntityManager entityManager, ParticipationRowMapper mapper,
                                        ParticipationReadSchema schema) {
        this.entityManager = Objects.requireNonNull(entityManager, "entityManager");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.schema = Objects.requireNonNull(schema, "schema");
    }

    @Override
    public List<ParticipationRows.Summary> findPage(long ownerId, ParticipationSearch search) {
        String sql = "SELECT " + SUMMARY_COLUMNS + PARTICIPATION + DIRECT_PROJECT_JOIN + ACTIVITY_JOIN
                + filters(search) + orderBy(search) + " OFFSET :rowOffset ROWS FETCH NEXT :pageSize ROWS ONLY";
        var query = session().createNativeQuery(schema.qualify(sql), Tuple.class);
        addSummaryScalars(query);
        bindFilters(query, ownerId, search);
        query.setParameter("rowOffset", search.offset());
        query.setParameter("pageSize", search.size());
        return query.getResultList().stream().map(mapper::summary).toList();
    }

    @Override
    public long count(long ownerId, ParticipationSearch search) {
        String sql = "SELECT COUNT(*) AS total_count" + PARTICIPATION + ACTIVITY_JOIN + filters(search);
        var query = session().createNativeQuery(schema.qualify(sql), Tuple.class);
        query.addScalar("total_count", Long.class);
        bindFilters(query, ownerId, search);
        return query.getSingleResult().get("total_count", Long.class);
    }

    @Override
    public Optional<ParticipationRows.Detail> findDetail(long ownerId, long participationId) {
        var query = session().createNativeQuery(schema.qualify(DETAIL), Tuple.class);
        addSummaryScalars(query);
        addScalars(query, Long.class, "project_id", "activity_id", "category_detail_id", "h_index");
        addScalars(query, LocalDateTime.class, "project_start", "project_end", "settlement_date",
                "book_date", "publication_date");
        addScalars(query, String.class, "participation_observation", "project_code", "project_name",
                "status_observation", "activity_name", "isbn", "publisher", "edition", "book_language",
                "doi", "journal", "quartile", "issn", "group_code", "group_status", "network_scope", "network_status");
        query.addScalar("activity_description", StandardBasicTypes.MATERIALIZED_CLOB);
        query.addScalar("sjr", BigDecimal.class);
        bindDetail(query, ownerId, participationId);
        return query.uniqueResultOptional().map(mapper::detail);
    }

    @Override
    public List<ParticipationRows.Function> findFunctions(long ownerId, List<Long> participationIds) {
        if (participationIds.isEmpty()) {
            return List.of();
        }
        var query = session().createNativeQuery(schema.qualify(FUNCTIONS), Tuple.class);
        query.addScalar("participation_id", Long.class);
        addScalars(query, String.class, "function_name", "function_description");
        query.setParameter("ownerId", ownerId);
        query.setParameterList("participationIds", participationIds, Long.class);
        return query.getResultList().stream().map(mapper::function).toList();
    }

    @Override
    public List<RelatedProject> findRelatedProjects(long ownerId, long participationId) {
        var query = session().createNativeQuery(schema.qualify(RELATED_PROJECTS), Tuple.class);
        query.addScalar("project_id", Long.class);
        addScalars(query, String.class, "project_code", "project_name", "project_status", "link_observation");
        bindDetail(query, ownerId, participationId);
        return query.getResultList().stream().map(mapper::relatedProject).toList();
    }

    private Session session() {
        return entityManager.unwrap(Session.class);
    }

    private static String filters(ParticipationSearch search) {
        String filters = OWNER;
        if (search.category() != null) {
            filters += " AND " + CATEGORY + " = :category";
        }
        if (search.status() != null) {
            filters += " AND p.estado = :status";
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

    private static void bindFilters(NativeQuery<?> query, long ownerId, ParticipationSearch search) {
        query.setParameter("ownerId", ownerId);
        if (search.category() != null) {
            query.setParameter("category", search.category().name());
        }
        if (search.status() != null) {
            query.setParameter("status", search.status().name());
        }
    }

    private static void bindDetail(NativeQuery<?> query, long ownerId, long participationId) {
        query.setParameter("ownerId", ownerId);
        query.setParameter("participationId", participationId);
    }

    private static void addSummaryScalars(NativeQuery<Tuple> query) {
        query.addScalar("participation_id", Long.class);
        addScalars(query, String.class, "category", "participation_name", "participation_status", "project_status");
        addScalars(query, LocalDateTime.class, "start_date", "end_date");
    }

    private static void addScalars(NativeQuery<Tuple> query, Class<?> type, String... aliases) {
        for (String alias : aliases) {
            query.addScalar(alias, type);
        }
    }
}
