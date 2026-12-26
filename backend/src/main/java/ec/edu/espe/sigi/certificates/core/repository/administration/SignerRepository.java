/**
 * Archivo: SignerRepository.java. Modulo: certificados.
 * Acceso JDBC a DIRECTOR_FIRMANTE (imagen en BLOB) y a personas candidatas a firmar.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class SignerRepository {

    private static final String SELECT_SUMMARY = """
            SELECT d.id_director_firmante, d.id_persona, p.nombres || ' ' || p.apellidos AS person_name,
                   d.cargo, d.fecha_inicio_vigencia, d.fecha_fin_vigencia, d.estado, d.tipo_archivo,
                   DBMS_LOB.GETLENGTH(d.firma_imagen) AS image_bytes, d.fecha_registro
            FROM CERTIFICADOS.DIRECTOR_FIRMANTE d
            JOIN CERTIFICADOS.PERSONA p ON p.id_persona = d.id_persona
            """;

    private final JdbcTemplate jdbc;

    public SignerRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public List<SignerDTO.Summary> findAll() {
        return jdbc.query(SELECT_SUMMARY + " ORDER BY d.fecha_registro DESC, d.id_director_firmante DESC",
                (rs, row) -> mapSummary(rs));
    }

    public Optional<SignerDTO.Summary> findById(long id) {
        return jdbc.query(SELECT_SUMMARY + " WHERE d.id_director_firmante = ?", (rs, row) -> mapSummary(rs), id)
                .stream().findFirst();
    }

    public Optional<SignerDTO.Active> findActive() {
        return jdbc.query("""
                SELECT d.id_director_firmante, d.id_persona, p.nombres || ' ' || p.apellidos AS person_name,
                       d.cargo, d.fecha_inicio_vigencia, d.tipo_archivo, d.firma_imagen
                FROM CERTIFICADOS.DIRECTOR_FIRMANTE d
                JOIN CERTIFICADOS.PERSONA p ON p.id_persona = d.id_persona
                WHERE d.estado = 'ACTIVO'
                """, (rs, row) -> {
            java.sql.Date start = rs.getDate("fecha_inicio_vigencia");
            return new SignerDTO.Active(rs.getLong("id_director_firmante"), rs.getLong("id_persona"),
                    rs.getString("person_name"), rs.getString("cargo"),
                    start == null ? null : start.toLocalDate(), rs.getString("tipo_archivo"),
                    rs.getBytes("firma_imagen"));
        }).stream().findFirst();
    }

    public Optional<LocalDate> activeStartDateForUpdate() {
        return jdbc.query("SELECT fecha_inicio_vigencia FROM CERTIFICADOS.DIRECTOR_FIRMANTE"
                + " WHERE estado = 'ACTIVO' FOR UPDATE", (rs, row) -> {
            java.sql.Date date = rs.getDate(1);
            return date == null ? null : date.toLocalDate();
        }).stream().findFirst();
    }

    public long insert(long personId, String position, LocalDate startDate, String contentType, byte[] image) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    INSERT INTO CERTIFICADOS.DIRECTOR_FIRMANTE
                        (id_persona, cargo, firma_imagen, tipo_archivo, fecha_inicio_vigencia, estado)
                    VALUES (?, ?, ?, ?, ?, 'ACTIVO')
                    """, new String[]{"ID_DIRECTOR_FIRMANTE"});
            ps.setLong(1, personId);
            ps.setString(2, position);
            ps.setBinaryStream(3, new ByteArrayInputStream(image), image.length);
            ps.setString(4, contentType);
            ps.setDate(5, java.sql.Date.valueOf(startDate));
            return ps;
        }, keys);
        var key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("No se obtuvo el identificador del firmante.");
        }
        return key.longValue();
    }

    public int closeActive(long id, LocalDate endDate) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.DIRECTOR_FIRMANTE
                SET estado = 'INACTIVO', fecha_fin_vigencia = ?
                WHERE id_director_firmante = ? AND estado = 'ACTIVO' AND ? > fecha_inicio_vigencia
                """, java.sql.Date.valueOf(endDate), id, java.sql.Date.valueOf(endDate));
    }

    public int updateActiveImage(byte[] image) {
        return jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    UPDATE CERTIFICADOS.DIRECTOR_FIRMANTE SET firma_imagen = ?
                    WHERE estado = 'ACTIVO'
                    """);
            ps.setBinaryStream(1, new ByteArrayInputStream(image), image.length);
            return ps;
        });
    }

    public boolean personExists(long personId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.PERSONA WHERE id_persona = ?",
                Long.class, personId);
        return count != null && count == 1;
    }

    public List<SignerDTO.PersonOption> searchPersons(String query) {
        String pattern = query == null || query.isBlank() ? "%" : "%" + query.trim().toUpperCase() + "%";
        return jdbc.query("""
                SELECT id_persona, cedula, nombres || ' ' || apellidos AS full_name
                FROM CERTIFICADOS.PERSONA
                WHERE TRANSLATE(UPPER(nombres || ' ' || apellidos), 'ÁÉÍÓÚÜÑ', 'AEIOUUN')
                          LIKE TRANSLATE(UPPER(?), 'ÁÉÍÓÚÜÑ', 'AEIOUUN')
                      OR UPPER(cedula) LIKE ?
                ORDER BY apellidos, nombres
                FETCH FIRST 20 ROWS ONLY
                """, (rs, row) -> new SignerDTO.PersonOption(rs.getLong(1), rs.getString(2), rs.getString(3)),
                pattern, pattern);
    }

    private static SignerDTO.Summary mapSummary(ResultSet rs) throws SQLException {
        java.sql.Date start = rs.getDate("fecha_inicio_vigencia");
        java.sql.Date end = rs.getDate("fecha_fin_vigencia");
        Timestamp registered = rs.getTimestamp("fecha_registro");
        return new SignerDTO.Summary(rs.getLong("id_director_firmante"), rs.getLong("id_persona"),
                rs.getString("person_name"), rs.getString("cargo"),
                start == null ? null : start.toLocalDate(), end == null ? null : end.toLocalDate(),
                rs.getString("estado"), rs.getString("tipo_archivo"), rs.getLong("image_bytes"),
                registered == null ? null : registered.toLocalDateTime());
    }
}
