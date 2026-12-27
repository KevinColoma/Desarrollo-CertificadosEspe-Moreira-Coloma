/**
 * Archivo: JdbcMyCertificateRepository.java. Modulo: certificados.
 * Consulta JDBC paginada y filtrable del historial de certificados propios emitidos.
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.MyCertificateDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public class JdbcMyCertificateRepository implements MyCertificateRepository {

    private static final String INNER = """
            SELECT 'INDIVIDUAL' AS kind, c.id_certificado AS ref_id, c.identificador AS identifier,
                   c.fecha_emision AS issued_at, s.id_participacion AS participation_id,
                   s.id_solicitud AS request_id, CAST(NULL AS NUMBER) AS item_count
            FROM CERTIFICADOS.CERTIFICADO c
            JOIN CERTIFICADOS.SOLICITUD_CERTIFICADO s ON s.id_solicitud = c.id_solicitud
            WHERE s.id_persona = ? AND s.id_caso IS NULL
            UNION ALL
            SELECT 'GRUPAL', g.id_certificado_grupal, g.identificador, g.fecha_emision,
                   CAST(NULL AS NUMBER), CAST(NULL AS NUMBER),
                   (SELECT COUNT(*) FROM CERTIFICADOS.CERTIFICADO_GRUPAL_ITEM i
                    WHERE i.id_certificado_grupal = g.id_certificado_grupal)
            FROM CERTIFICADOS.CERTIFICADO_GRUPAL g
            WHERE g.id_persona = ? AND g.identificador IS NOT NULL
            """;

    private final JdbcTemplate jdbc;

    @Autowired
    public JdbcMyCertificateRepository(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    JdbcMyCertificateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<MyCertificateDTO.Item> findByOwner(long ownerPersonId, Search search) {
        List<Object> args = new ArrayList<>();
        String filter = filter(ownerPersonId, search, args);
        args.add((long) search.page() * search.size());
        args.add(search.size());
        return jdbc.query("SELECT * FROM (" + INNER + ") x WHERE 1 = 1" + filter
                + " ORDER BY x.issued_at DESC, x.ref_id DESC, x.kind ASC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (rs, row) -> map(rs), args.toArray());
    }

    @Override
    public long countByOwner(long ownerPersonId, Search search) {
        List<Object> args = new ArrayList<>();
        String filter = filter(ownerPersonId, search, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + INNER + ") x WHERE 1 = 1" + filter,
                Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    private static String filter(long ownerPersonId, Search search, List<Object> args) {
        args.add(ownerPersonId);
        args.add(ownerPersonId);
        StringBuilder sql = new StringBuilder();
        if (search.kind() != null) {
            sql.append(" AND x.kind = ?");
            args.add(search.kind().name());
        }
        if (search.query() != null) {
            String escaped = search.query().trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            String pattern = "%" + escaped + "%";
            sql.append(" AND (LOWER(x.identifier) LIKE ? ESCAPE '\\'"
                    + " OR TO_CHAR(x.participation_id) LIKE ? ESCAPE '\\')");
            args.add(pattern);
            args.add(pattern);
        }
        if (search.year() != null) {
            sql.append(" AND TO_CHAR(x.issued_at, 'YYYY') = ?");
            args.add(String.valueOf(search.year()));
        }
        return sql.toString();
    }

    private static MyCertificateDTO.Item map(ResultSet rs) throws SQLException {
        return new MyCertificateDTO.Item(MyCertificateDTO.Kind.valueOf(rs.getString("kind")),
                rs.getLong("ref_id"), rs.getString("identifier"),
                rs.getTimestamp("issued_at").toLocalDateTime(), nullableLong(rs, "participation_id"),
                nullableLong(rs, "request_id"), nullableLong(rs, "item_count"));
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
