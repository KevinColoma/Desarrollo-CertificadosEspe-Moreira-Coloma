/**
 * Archivo: SignerRepository.java. Modulo: certificados.
 * Acceso JDBC a DIRECTOR_FIRMANTE (imagen y firma electronica cifrada) y a personas candidatas a firmar.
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
                   DBMS_LOB.GETLENGTH(d.firma_imagen) AS image_bytes, d.fecha_registro,
                   d.p12_alias, d.p12_titular, d.p12_emisor, d.p12_numero_serie, d.p12_huella_sha256,
                   d.p12_valido_desde, d.p12_valido_hasta, d.p12_registrado_en
            FROM CERTIFICADOS.DIRECTOR_FIRMANTE d
            JOIN CERTIFICADOS.PERSONA p ON p.id_persona = d.id_persona
            """;

    @SuppressWarnings("java:S6218") // Material cifrado de firma: no se compara por contenido.
    public record P12Data(byte[] encryptedArchive, byte[] encryptedPassword, String alias, String holder,
                          String issuer, String serial, String fingerprint, LocalDate validFrom,
                          LocalDate validTo, LocalDateTime registeredAt) {
    }

    @SuppressWarnings("java:S6218") // Material cifrado de firma: no se compara por contenido.
    public record EncryptedP12(byte[] archive, byte[] password) {
    }

    private final JdbcTemplate jdbc;

    @org.springframework.beans.factory.annotation.Autowired
    public SignerRepository(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    SignerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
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

    public Optional<EncryptedP12> findEncryptedP12BySignerId(long directorSignerId) {
        return jdbc.query("""
                SELECT d.p12_archivo_cifrado, d.p12_clave_cifrada
                FROM CERTIFICADOS.DIRECTOR_FIRMANTE d
                WHERE d.id_director_firmante = ?
                  AND d.p12_archivo_cifrado IS NOT NULL AND d.p12_clave_cifrada IS NOT NULL
                """, (rs, row) -> new EncryptedP12(rs.getBytes("p12_archivo_cifrado"),
                rs.getBytes("p12_clave_cifrada")), directorSignerId).stream().findFirst();
    }

    public Optional<LocalDate> activeStartDateForUpdate() {
        return jdbc.query("SELECT fecha_inicio_vigencia FROM CERTIFICADOS.DIRECTOR_FIRMANTE"
                + " WHERE estado = 'ACTIVO' FOR UPDATE", (rs, row) -> {
            java.sql.Date date = rs.getDate(1);
            return date == null ? null : date.toLocalDate();
        }).stream().findFirst();
    }

    public LocalDate latestEndDateExcluding(long signerId) {
        return jdbc.query("""
                SELECT MAX(fecha_fin_vigencia) FROM CERTIFICADOS.DIRECTOR_FIRMANTE
                WHERE id_director_firmante <> ?
                """, rs -> {
            if (!rs.next()) {
                return null;
            }
            java.sql.Date date = rs.getDate(1);
            return date == null ? null : date.toLocalDate();
        }, signerId);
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

    public int updateImage(long signerId, String contentType, byte[] image) {
        return jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    UPDATE CERTIFICADOS.DIRECTOR_FIRMANTE
                    SET firma_imagen = ?, tipo_archivo = ?
                    WHERE id_director_firmante = ? AND estado = 'ACTIVO'
                    """);
            ps.setBinaryStream(1, new ByteArrayInputStream(image), image.length);
            ps.setString(2, contentType);
            ps.setLong(3, signerId);
            return ps;
        });
    }

    public int updateSigner(long signerId, long personId, String position, LocalDate startDate) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.DIRECTOR_FIRMANTE
                SET id_persona = ?, cargo = ?, fecha_inicio_vigencia = ?
                WHERE id_director_firmante = ? AND estado = 'ACTIVO'
                """, personId, position, java.sql.Date.valueOf(startDate), signerId);
    }

    public int updateP12(long signerId, P12Data data) {
        return jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    UPDATE CERTIFICADOS.DIRECTOR_FIRMANTE
                    SET p12_archivo_cifrado = ?, p12_clave_cifrada = ?, p12_alias = ?,
                        p12_titular = ?, p12_emisor = ?, p12_numero_serie = ?, p12_huella_sha256 = ?,
                        p12_valido_desde = ?, p12_valido_hasta = ?, p12_registrado_en = ?
                    WHERE id_director_firmante = ? AND estado = 'ACTIVO'
                    """);
            ps.setBinaryStream(1, new ByteArrayInputStream(data.encryptedArchive()),
                    data.encryptedArchive().length);
            ps.setBinaryStream(2, new ByteArrayInputStream(data.encryptedPassword()),
                    data.encryptedPassword().length);
            ps.setString(3, data.alias());
            ps.setString(4, data.holder());
            ps.setString(5, data.issuer());
            ps.setString(6, data.serial());
            ps.setString(7, data.fingerprint());
            ps.setDate(8, java.sql.Date.valueOf(data.validFrom()));
            ps.setDate(9, java.sql.Date.valueOf(data.validTo()));
            ps.setTimestamp(10, Timestamp.valueOf(data.registeredAt()));
            ps.setLong(11, signerId);
            return ps;
        });
    }

    public int clearP12(long signerId) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.DIRECTOR_FIRMANTE
                SET p12_archivo_cifrado = NULL, p12_clave_cifrada = NULL, p12_alias = NULL,
                    p12_titular = NULL, p12_emisor = NULL, p12_numero_serie = NULL,
                    p12_huella_sha256 = NULL, p12_valido_desde = NULL, p12_valido_hasta = NULL,
                    p12_registrado_en = NULL
                WHERE id_director_firmante = ? AND estado = 'ACTIVO'
                """, signerId);
    }

    public boolean personExists(long personId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.PERSONA WHERE id_persona = ?",
                Long.class, personId);
        return count != null && count == 1;
    }

    public boolean identificationExists(String identification, long excludePersonId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.PERSONA
                WHERE UPPER(cedula) = UPPER(?) AND id_persona <> ?
                """, Long.class, identification, excludePersonId);
        return count != null && count > 0;
    }

    public boolean teacherIdExists(String teacherId, long excludePersonId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.PERSONA
                WHERE UPPER(id_docente) = UPPER(?) AND id_persona <> ?
                """, Long.class, teacherId, excludePersonId);
        return count != null && count > 0;
    }

    public long insertPerson(SignerDTO.NewPerson person) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    INSERT INTO CERTIFICADOS.PERSONA
                        (cedula, id_docente, nombres, apellidos, correo, departamento)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, new String[]{"ID_PERSONA"});
            ps.setString(1, person.identification());
            ps.setString(2, person.teacherId());
            ps.setString(3, person.firstNames());
            ps.setString(4, person.lastNames());
            ps.setString(5, person.email());
            ps.setString(6, person.department());
            return ps;
        }, keys);
        var key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("No se obtuvo el identificador de la persona.");
        }
        return key.longValue();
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
                registered == null ? null : registered.toLocalDateTime(), mapElectronicSignature(rs));
    }

    private static SignerDTO.ElectronicSignature mapElectronicSignature(ResultSet rs) throws SQLException {
        String fingerprint = rs.getString("p12_huella_sha256");
        if (fingerprint == null) {
            return null;
        }
        java.sql.Date validFrom = rs.getDate("p12_valido_desde");
        java.sql.Date validTo = rs.getDate("p12_valido_hasta");
        Timestamp p12Registered = rs.getTimestamp("p12_registrado_en");
        return new SignerDTO.ElectronicSignature(rs.getString("p12_alias"), rs.getString("p12_titular"),
                rs.getString("p12_emisor"), rs.getString("p12_numero_serie"), fingerprint,
                validFrom == null ? null : validFrom.toLocalDate(),
                validTo == null ? null : validTo.toLocalDate(),
                p12Registered == null ? null : p12Registered.toLocalDateTime());
    }
}
