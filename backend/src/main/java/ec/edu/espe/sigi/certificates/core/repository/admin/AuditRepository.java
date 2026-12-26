/**
 * Archivo: AuditRepository.java. Modulo: certificados.
 * Persistencia y consulta paginada de AUDITORIA con filtros por accion, usuario y rango de fechas.
 */
package ec.edu.espe.sigi.certificates.core.repository.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AuditDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class AuditRepository {

    private static final String FROM = " FROM CERTIFICADOS.AUDITORIA a WHERE 1 = 1";

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public AuditRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.named = new NamedParameterJdbcTemplate(dataSource);
    }

    public void insert(LocalDateTime date, String username, Long personId, String action, String entity,
                       String entityId, String detail, String ip) {
        jdbc.update("""
                INSERT INTO CERTIFICADOS.AUDITORIA
                    (fecha, usuario, id_persona, accion, entidad, entidad_id, detalle, direccion_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, Timestamp.valueOf(date), username, personId, action, entity, entityId, detail, ip);
    }

    public List<AuditDTO.Entry> search(String action, String username, LocalDate from, LocalDate to,
                                       int offset, int size) {
        String sql = "SELECT a.id_auditoria, a.fecha, a.usuario, a.id_persona, a.accion, a.entidad, "
                + "a.entidad_id, a.detalle, a.direccion_ip" + FROM + filters(action, username, from, to)
                + " ORDER BY a.fecha DESC, a.id_auditoria DESC"
                + " OFFSET :rowOffset ROWS FETCH NEXT :pageSize ROWS ONLY";
        return named.query(sql, params(action, username, from, to)
                .addValue("rowOffset", offset).addValue("pageSize", size), (rs, row) -> mapEntry(rs));
    }

    public long count(String action, String username, LocalDate from, LocalDate to) {
        Long total = named.queryForObject("SELECT COUNT(*)" + FROM + filters(action, username, from, to),
                params(action, username, from, to), Long.class);
        return total == null ? 0 : total;
    }

    private static String filters(String action, String username, LocalDate from, LocalDate to) {
        return (action == null || action.isBlank() ? "" : " AND UPPER(a.accion) = :action")
                + (username == null || username.isBlank() ? "" : " AND UPPER(a.usuario) LIKE :username")
                + (from == null ? "" : " AND a.fecha >= :fromDate")
                + (to == null ? "" : " AND a.fecha < :toDateExclusive");
    }

    private static MapSqlParameterSource params(String action, String username, LocalDate from, LocalDate to) {
        var params = new MapSqlParameterSource();
        if (action != null && !action.isBlank()) {
            params.addValue("action", action.trim().toUpperCase());
        }
        if (username != null && !username.isBlank()) {
            params.addValue("username", "%" + username.trim().toUpperCase() + "%");
        }
        if (from != null) {
            params.addValue("fromDate", Timestamp.valueOf(from.atStartOfDay()));
        }
        if (to != null) {
            params.addValue("toDateExclusive", Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        }
        return params;
    }

    private static AuditDTO.Entry mapEntry(ResultSet rs) throws SQLException {
        Timestamp date = rs.getTimestamp("fecha");
        long person = rs.getLong("id_persona");
        boolean personNull = rs.wasNull();
        return new AuditDTO.Entry(rs.getLong("id_auditoria"), date == null ? null : date.toLocalDateTime(),
                rs.getString("usuario"), personNull ? null : person, rs.getString("accion"),
                rs.getString("entidad"), rs.getString("entidad_id"), rs.getString("detalle"),
                rs.getString("direccion_ip"));
    }
}
