/**
 * Archivo: InternalRequestQueryRepository.java. Modulo: certificados.
 * Ejecuta solo consultas de solicitudes internas de un titular en el esquema V2.
 */
package ec.edu.espe.sigi.certificates.core.repository.requests;

import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow.CertificateSummary;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class InternalRequestQueryRepository implements InternalRequestReadRepository {

    private static final String OWN_INTERNAL_REQUESTS = """
            FROM TESIS_ESPE.SOLICITUD_CERTIFICADO s
            """;
    private static final String SCOPE = """
            WHERE s.id_persona = :ownerId AND s.id_caso IS NULL
            """;
    private static final String SELECT_SUMMARY = """
            SELECT s.id_solicitud AS request_id, s.id_participacion AS participation_id,
                   s.estado AS request_status, s.fecha_solicitud AS requested_at,
                   c.id_certificado AS certificate_id, c.identificador AS certificate_identifier,
                   c.fecha_emision AS issued_at
            """ + OWN_INTERNAL_REQUESTS + """
            LEFT JOIN TESIS_ESPE.CERTIFICADO c ON c.id_solicitud = s.id_solicitud
            """ + SCOPE;
    private static final String PARTICIPATION_FILTER = " AND s.id_participacion = :participationId\n";
    private static final String ISSUED_FILTER = " AND s.estado = 'EMITIDA'\n";

    private final EntityManager entityManager;

    @Override
    public List<InternalRequestRow> findPage(long ownerId, InternalRequestSearch search) {
        String filter = filters(search);
        var query = summaryQuery(SELECT_SUMMARY + filter + """
                ORDER BY s.fecha_solicitud DESC, s.id_solicitud DESC
                OFFSET :rowOffset ROWS FETCH NEXT :pageSize ROWS ONLY
                """);
        bindScope(query, ownerId, search.participationId());
        query.setParameter("rowOffset", search.offset());
        query.setParameter("pageSize", search.size());
        return query.getResultList().stream().map(InternalRequestQueryRepository::row).toList();
    }

    @Override
    public long count(long ownerId, InternalRequestSearch search) {
        String filter = filters(search);
        var query = session().createNativeQuery("SELECT COUNT(*) AS total_count\n" + OWN_INTERNAL_REQUESTS + SCOPE
                + filter, Tuple.class);
        query.addScalar("total_count", Long.class);
        bindScope(query, ownerId, search.participationId());
        return query.getSingleResult().get("total_count", Long.class);
    }

    @Override
    public Optional<InternalRequestRow> findDetail(long ownerId, long requestId) {
        var query = summaryQuery(SELECT_SUMMARY + " AND s.id_solicitud = :requestId");
        query.setParameter("ownerId", ownerId);
        query.setParameter("requestId", requestId);
        return query.uniqueResultOptional().map(InternalRequestQueryRepository::row);
    }

    private NativeQuery<Tuple> summaryQuery(String sql) {
        return session().createNativeQuery(sql, Tuple.class)
                .addScalar("request_id", Long.class)
                .addScalar("participation_id", Long.class)
                .addScalar("request_status", String.class)
                .addScalar("requested_at", LocalDateTime.class)
                .addScalar("certificate_id", Long.class)
                .addScalar("certificate_identifier", String.class)
                .addScalar("issued_at", LocalDateTime.class);
    }

    private Session session() {
        return entityManager.unwrap(Session.class);
    }

    private static String filters(InternalRequestSearch search) {
        return (search.participationId() == null ? "" : PARTICIPATION_FILTER)
                + (search.issuedOnly() ? ISSUED_FILTER : "");
    }

    private static void bindScope(NativeQuery<?> query, long ownerId, Long participationId) {
        query.setParameter("ownerId", ownerId);
        if (participationId != null) {
            query.setParameter("participationId", participationId);
        }
    }

    private static InternalRequestRow row(Tuple tuple) {
        Long certificateId = tuple.get("certificate_id", Long.class);
        var certificate = certificateId == null ? null : new CertificateSummary(certificateId,
                tuple.get("certificate_identifier", String.class), tuple.get("issued_at", LocalDateTime.class));
        return new InternalRequestRow(tuple.get("request_id", Long.class), tuple.get("participation_id", Long.class),
                tuple.get("request_status", String.class), tuple.get("requested_at", LocalDateTime.class), certificate);
    }
}
