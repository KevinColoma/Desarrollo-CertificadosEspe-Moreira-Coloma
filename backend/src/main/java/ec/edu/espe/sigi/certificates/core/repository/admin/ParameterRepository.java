/**
 * Archivo: ParameterRepository.java. Modulo: certificados.
 * Acceso JDBC a PARAMETRO_SISTEMA del esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.ParameterDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class ParameterRepository {

    private final JdbcTemplate jdbc;

    public ParameterRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public Optional<ParameterDTO> find(String key) {
        return jdbc.query("""
                SELECT clave, valor, descripcion, tipo, fecha_actualizacion, usuario_actualizacion
                FROM CERTIFICADOS.PARAMETRO_SISTEMA WHERE clave = ?
                """, (rs, row) -> map(rs), key).stream().findFirst();
    }

    public List<ParameterDTO> findAll() {
        return jdbc.query("""
                SELECT clave, valor, descripcion, tipo, fecha_actualizacion, usuario_actualizacion
                FROM CERTIFICADOS.PARAMETRO_SISTEMA ORDER BY clave
                """, (rs, row) -> map(rs));
    }

    public int update(String key, String value, String username) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.PARAMETRO_SISTEMA
                SET valor = ?, fecha_actualizacion = LOCALTIMESTAMP, usuario_actualizacion = ?
                WHERE clave = ?
                """, value, username, key);
    }

    private static ParameterDTO map(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp updated = rs.getTimestamp("fecha_actualizacion");
        return new ParameterDTO(rs.getString("clave"), rs.getString("valor"), rs.getString("descripcion"),
                rs.getString("tipo"), updated == null ? null : updated.toLocalDateTime(),
                rs.getString("usuario_actualizacion"));
    }
}
