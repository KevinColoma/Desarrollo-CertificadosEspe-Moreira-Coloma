
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow.CertificateSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Lectura de solicitudes internas en SIGI4C.
 *
 * No es un bean de Spring: su integracion sera explicita.
 * En produccion recibe exclusivamente el acceso RO protegido.
 */
public final class Sigi4cInternalRequestReadAdapter {

    private static final String COLUMNS = """
            id_solicitud, id_participacion, estado,
            fecha_solicitud, id_certificado,
            identificador, fecha_emision
            """;

    private static final String SOURCE = """
            FROM SIGI4C_OWNER.V_RO_SOLICITUD_INTERNA
            WHERE id_persona = :ownerId
            """;

    private static final RowMapper<InternalRequestRow> MAPPER =
            (rs, rowNumber) -> {
                long certificateId = rs.getLong("id_certificado");
                boolean hasCertificate = !rs.wasNull();

                CertificateSummary certificate = hasCertificate
                        ? new CertificateSummary(
                                certificateId,
                                rs.getString("identificador"),
                                timestamp(rs.getTimestamp("fecha_emision")))
                        : null;

                return new InternalRequestRow(
                        rs.getLong("id_solicitud"),
                        rs.getLong("id_participacion"),
                        rs.getString("estado"),
                        timestamp(rs.getTimestamp("fecha_solicitud")),
                        certificate);
            };

    private final NamedParameterJdbcTemplate jdbc;

    public Sigi4cInternalRequestReadAdapter(
            Sigi4cDataSourceConfiguration.Pools pools) {
        this(Objects.requireNonNull(pools, "pools").read());
    }

    // Constructor de alcance de paquete para pruebas aisladas con H2.
    Sigi4cInternalRequestReadAdapter(DataSource dataSource) {
        this.jdbc = new NamedParameterJdbcTemplate(
                Objects.requireNonNull(dataSource, "dataSource"));
    }

    public List<InternalRequestRow> findPage(
            long ownerId, Long participationId, long offset, int size) {
        return findPage(ownerId, participationId, offset, size, false);
    }

    public List<InternalRequestRow> findPage(
            long ownerId, Long participationId, long offset, int size, boolean issuedOnly) {

        requirePositive(ownerId);
        if (offset < 0 || size <= 0) {
            throw new IllegalArgumentException("Paginacion invalida.");
        }

        var params = parameters(ownerId, participationId)
                .addValue("rowOffset", offset)
                .addValue("pageSize", size);

        String sql = "SELECT " + COLUMNS + "\n"
                + SOURCE + participationFilter(participationId) + issuedFilter(issuedOnly)
                + """
                  ORDER BY fecha_solicitud DESC, id_solicitud DESC
                  OFFSET :rowOffset ROWS
                  FETCH NEXT :pageSize ROWS ONLY
                  """;

        return jdbc.query(sql, params, MAPPER);
    }

    public long count(long ownerId, Long participationId) {
        return count(ownerId, participationId, false);
    }

    public long count(long ownerId, Long participationId, boolean issuedOnly) {
        requirePositive(ownerId);

        String sql = "SELECT COUNT(*)\n"
                + SOURCE + participationFilter(participationId) + issuedFilter(issuedOnly);

        Long result = jdbc.queryForObject(
                sql, parameters(ownerId, participationId), Long.class);

        return Objects.requireNonNull(result);
    }

    public Optional<InternalRequestRow> findDetail(
            long ownerId, long requestId) {

        requirePositive(ownerId);
        requirePositive(requestId);

        String sql = "SELECT " + COLUMNS + "\n"
                + SOURCE + " AND id_solicitud = :requestId";

        var params = parameters(ownerId, null)
                .addValue("requestId", requestId);

        return jdbc.query(sql, params, MAPPER)
                .stream()
                .findFirst();
    }

    private static MapSqlParameterSource parameters(
            long ownerId, Long participationId) {

        var params = new MapSqlParameterSource()
                .addValue("ownerId", ownerId);

        if (participationId != null) {
            requirePositive(participationId);
            params.addValue("participationId", participationId);
        }

        return params;
    }

    private static String participationFilter(Long participationId) {
        return participationId == null
                ? ""
                : " AND id_participacion = :participationId\n";
    }

    private static String issuedFilter(boolean issuedOnly) {
        return issuedOnly ? " AND estado = 'EMITIDA'\n" : "";
    }

    private static LocalDateTime timestamp(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private static void requirePositive(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("Identificador invalido.");
        }
    }
}
