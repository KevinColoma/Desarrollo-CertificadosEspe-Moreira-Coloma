/**
 * Archivo: TemplateRepository.java. Modulo: certificados.
 * Acceso JDBC a PLANTILLA_CERTIFICADO (contenido CLOB) en el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.admin.TemplateDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.io.StringReader;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class TemplateRepository {

    private final JdbcTemplate jdbc;

    public TemplateRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public Optional<TemplateDTO.Detail> findActive() {
        String sql = """
                SELECT p.id_plantilla, p.codigo, p.nombre, p.version, p.estado, p.contenido_html,
                       p.fecha_registro, p.fecha_actualizacion, p.usuario_actualizacion
                FROM CERTIFICADOS.PLANTILLA_CERTIFICADO p
                WHERE p.estado = 'ACTIVA'
                  AND p.codigo = NVL((SELECT valor FROM CERTIFICADOS.PARAMETRO_SISTEMA
                                      WHERE clave = 'PLANTILLA_ACTIVA'),
                                     (SELECT MIN(codigo) FROM CERTIFICADOS.PLANTILLA_CERTIFICADO WHERE estado = 'ACTIVA'))
                """;
        return jdbc.query(sql, (rs, row) -> mapDetail(rs)).stream().findFirst();
    }

    public Optional<TemplateDTO.Detail> findById(long id) {
        return jdbc.query("""
                SELECT id_plantilla, codigo, nombre, version, estado, contenido_html,
                       fecha_registro, fecha_actualizacion, usuario_actualizacion
                FROM CERTIFICADOS.PLANTILLA_CERTIFICADO WHERE id_plantilla = ?
                """, (rs, row) -> mapDetail(rs), id).stream().findFirst();
    }

    public List<TemplateDTO.Summary> findAll() {
        return jdbc.query("""
                SELECT p.id_plantilla, p.codigo, p.nombre, p.version, p.estado,
                       p.fecha_registro, p.fecha_actualizacion, p.usuario_actualizacion,
                       DBMS_LOB.GETLENGTH(p.contenido_html) AS content_length
                FROM CERTIFICADOS.PLANTILLA_CERTIFICADO p
                ORDER BY p.estado, p.codigo
                """, (rs, row) -> {
            Timestamp registered = rs.getTimestamp("fecha_registro");
            Timestamp updated = rs.getTimestamp("fecha_actualizacion");
            return new TemplateDTO.Summary(rs.getLong("id_plantilla"), rs.getString("codigo"),
                    rs.getString("nombre"), rs.getString("version"), rs.getString("estado"),
                    registered == null ? null : registered.toLocalDateTime(),
                    updated == null ? null : updated.toLocalDateTime(),
                    rs.getString("usuario_actualizacion"), rs.getLong("content_length"));
        });
    }

    private static final String UPDATE_CONTENT_SQL = """
            UPDATE CERTIFICADOS.PLANTILLA_CERTIFICADO
            SET version = ?, contenido_html = ?, fecha_actualizacion = LOCALTIMESTAMP,
                usuario_actualizacion = ?
            WHERE id_plantilla = ?
            """;

    public int updateContent(long id, String version, String content, String username) {
        return jdbc.update(connection -> {
            var ps = connection.prepareStatement(UPDATE_CONTENT_SQL);
            ps.setString(1, version);
            ps.setCharacterStream(2, new StringReader(content), content.length());
            ps.setString(3, username);
            ps.setLong(4, id);
            return ps;
        });
    }

    private static TemplateDTO.Detail mapDetail(ResultSet rs) throws SQLException {
        Timestamp registered = rs.getTimestamp("fecha_registro");
        Timestamp updated = rs.getTimestamp("fecha_actualizacion");
        return new TemplateDTO.Detail(rs.getLong("id_plantilla"), rs.getString("codigo"),
                rs.getString("nombre"), rs.getString("version"), rs.getString("estado"),
                toDateTime(registered), toDateTime(updated), rs.getString("usuario_actualizacion"),
                rs.getString("contenido_html"));
    }

    private static LocalDateTime toDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
