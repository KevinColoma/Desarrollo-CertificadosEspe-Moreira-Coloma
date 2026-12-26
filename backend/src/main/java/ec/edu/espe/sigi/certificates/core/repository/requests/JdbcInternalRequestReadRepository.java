/**
 * Archivo: JdbcInternalRequestReadRepository.java. Modulo: certificados.
 * Consulta JDBC de solicitudes internas propias (id_caso nulo) sobre el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.requests;

import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow.CertificateSummary;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcInternalRequestReadRepository implements InternalRequestReadRepository {

    private static final String SELECT_SUMMARY = """
            SELECT s.id_solicitud AS request_id, s.id_participacion AS participation_id,
                   s.estado AS request_status, s.fecha_solicitud AS requested_at,
                   c.id_certificado AS certificate_id, c.identificador AS certificate_identifier,
                   c.fecha_emision AS issued_at
            FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
            LEFT JOIN CERTIFICADOS.CERTIFICADO c ON c.id_solicitud = s.id_solicitud
            WHERE s.id_persona = :ownerId AND s.id_caso IS NULL
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcInternalRequestReadRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<InternalRequestRow> findPage(long ownerId, InternalRequestSearch search) {
        var params = parameters(ownerId, search)
                .addValue("rowOffset", search.offset())
                .addValue("pageSize", search.size());
        String sql = SELECT_SUMMARY + filters(search)
                + " ORDER BY s.fecha_solicitud DESC, s.id_solicitud DESC"
                + " OFFSET :rowOffset ROWS FETCH NEXT :pageSize ROWS ONLY";
        return jdbc.query(sql, params, (row, index) -> map(row));
    }

    @Override
    public long count(long ownerId, InternalRequestSearch search) {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s"
                + " WHERE s.id_persona = :ownerId AND s.id_caso IS NULL" + filters(search),
                parameters(ownerId, search), Long.class);
        return total == null ? 0 : total;
    }

    @Override
    public Optional<InternalRequestRow> findDetail(long ownerId, long requestId) {
        var params = new MapSqlParameterSource()
                .addValue("ownerId", ownerId)
                .addValue("requestId", requestId);
        return jdbc.query(SELECT_SUMMARY + " AND s.id_solicitud = :requestId", params,
                (row, index) -> map(row)).stream().findFirst();
    }

    private static String filters(InternalRequestSearch search) {
        return (search.participationId() == null ? "" : " AND s.id_participacion = :participationId\n")
                + (search.issuedOnly() ? " AND s.estado = 'EMITIDA'\n" : "");
    }

    private static MapSqlParameterSource parameters(long ownerId, InternalRequestSearch search) {
        var params = new MapSqlParameterSource().addValue("ownerId", ownerId);
        if (search.participationId() != null) {
            params.addValue("participationId", search.participationId());
        }
        return params;
    }

    private static InternalRequestRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
        long certificateId = rs.getLong("certificate_id");
        boolean hasCertificate = !rs.wasNull();
        var certificate = hasCertificate ? new CertificateSummary(certificateId,
                rs.getString("certificate_identifier"), time(rs.getTimestamp("issued_at"))) : null;
        return new InternalRequestRow(rs.getLong("request_id"), rs.getLong("participation_id"),
                rs.getString("request_status"), time(rs.getTimestamp("requested_at")), certificate);
    }

    private static LocalDateTime time(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
