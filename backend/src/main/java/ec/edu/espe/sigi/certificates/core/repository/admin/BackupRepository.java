/**
 * Archivo: BackupRepository.java. Modulo: certificados.
 * Registro y consulta de respaldos generados (RESPALDO) en el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.BackupDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class BackupRepository {

    private final JdbcTemplate jdbc;

    public BackupRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public long insert(String fileName, String path, long sizeBytes, String username, String observation) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    INSERT INTO CERTIFICADOS.RESPALDO
                        (nombre_archivo, ruta, tamano_bytes, usuario, estado, observacion)
                    VALUES (?, ?, ?, ?, 'GENERADO', ?)
                    """, new String[]{"ID_RESPALDO"});
            ps.setString(1, fileName);
            ps.setString(2, path);
            ps.setLong(3, sizeBytes);
            ps.setString(4, username);
            ps.setString(5, observation);
            return ps;
        }, keys);
        var key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("No se obtuvo el identificador del respaldo.");
        }
        return key.longValue();
    }

    public List<BackupDTO> findAll() {
        return jdbc.query("""
                SELECT id_respaldo, nombre_archivo, ruta, tamano_bytes, fecha_generacion,
                       usuario, estado, observacion
                FROM CERTIFICADOS.RESPALDO ORDER BY fecha_generacion DESC, id_respaldo DESC
                """, (rs, row) -> mapRow(rs));
    }

    public Optional<BackupDTO> findById(long id) {
        return jdbc.query("""
                SELECT id_respaldo, nombre_archivo, ruta, tamano_bytes, fecha_generacion,
                       usuario, estado, observacion
                FROM CERTIFICADOS.RESPALDO WHERE id_respaldo = ?
                """, (rs, row) -> mapRow(rs), id).stream().findFirst();
    }

    public Optional<String> findPath(long id) {
        return jdbc.query("SELECT ruta FROM CERTIFICADOS.RESPALDO WHERE id_respaldo = ?",
                (rs, row) -> rs.getString(1), id).stream().findFirst();
    }

    @SuppressWarnings("unused")
    private static BackupDTO mapRow(ResultSet rs) throws SQLException {
        Timestamp generated = rs.getTimestamp("fecha_generacion");
        return new BackupDTO(rs.getLong("id_respaldo"), rs.getString("nombre_archivo"),
                rs.getLong("tamano_bytes"), generated == null ? null : generated.toLocalDateTime(),
                rs.getString("usuario"), rs.getString("estado"), rs.getString("observacion"));
    }
}
