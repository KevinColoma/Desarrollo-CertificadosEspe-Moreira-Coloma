/**
 * Archivo: JdbcUserAccountRepository.java. Modulo: certificados.
 * Acceso JDBC a USUARIO, PERSONA, PERSONA_ROL, ROL_PERMISO y PERMISO en el esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.model.identity.UserAccount;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcUserAccountRepository implements UserAccountRepository {

    private static final String ACCOUNT_SELECT = """
            SELECT u.id_usuario, u.id_persona, u.nombre_usuario, u.clave_hash, u.estado,
                   u.requiere_cambio_clave, u.intentos_fallidos, u.fecha_bloqueo,
                   p.nombres || ' ' || p.apellidos AS nombre_completo, p.correo
            FROM CERTIFICADOS.USUARIO u
            JOIN CERTIFICADOS.PERSONA p ON p.id_persona = u.id_persona
            """;

    private final JdbcTemplate jdbc;

    public JdbcUserAccountRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        var rows = jdbc.query(ACCOUNT_SELECT + " WHERE u.nombre_usuario = ?", (rs, row) -> mapAccount(rs),
                username);
        return rows.stream().findFirst().map(this::withAuthorities);
    }

    @Override
    public Optional<UserAccount> findById(long idUsuario) {
        var rows = jdbc.query(ACCOUNT_SELECT + " WHERE u.id_usuario = ?", (rs, row) -> mapAccount(rs), idUsuario);
        return rows.stream().findFirst().map(this::withAuthorities);
    }

    @Override
    public List<UserAccount> findAll() {
        return jdbc.query(ACCOUNT_SELECT + " ORDER BY u.nombre_usuario", (rs, row) -> mapAccount(rs)).stream()
                .map(this::withAuthorities)
                .toList();
    }

    @Override
    public boolean usernameExists(String username, Long excludeUserId) {
        if (excludeUserId == null) {
            Long count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM CERTIFICADOS.USUARIO WHERE nombre_usuario = ?", Long.class, username);
            return count != null && count > 0;
        }
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM CERTIFICADOS.USUARIO WHERE nombre_usuario = ? AND id_usuario <> ?",
                Long.class, username, excludeUserId);
        return count != null && count > 0;
    }

    private static final String INSERT_USER_SQL = """
            INSERT INTO CERTIFICADOS.USUARIO
                (id_persona, nombre_usuario, clave_hash, estado, requiere_cambio_clave,
                 intentos_fallidos, fecha_registro)
            VALUES (?, ?, ?, ?, ?, 0, LOCALTIMESTAMP)
            """;

    @Override
    public long create(CreateUser create) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(INSERT_USER_SQL, new String[]{"ID_USUARIO"});
            ps.setLong(1, create.personId());
            ps.setString(2, create.username());
            ps.setString(3, create.passwordHash());
            ps.setString(4, create.status());
            ps.setInt(5, create.mustChangePassword() ? 1 : 0);
            return ps;
        }, keys);
        var key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("No se obtuvo el identificador de la cuenta creada.");
        }
        return key.longValue();
    }

    @Override
    public int updatePassword(long idUsuario, String passwordHash, boolean mustChangePassword) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.USUARIO
                SET clave_hash = ?, requiere_cambio_clave = ?, intentos_fallidos = 0, fecha_bloqueo = NULL,
                    estado = CASE WHEN estado = 'BLOQUEADO' THEN 'ACTIVO' ELSE estado END,
                    fecha_actualizacion = LOCALTIMESTAMP
                WHERE id_usuario = ?
                """, passwordHash, mustChangePassword ? 1 : 0, idUsuario);
    }

    @Override
    public int updateStatus(long idUsuario, String status, LocalDateTime now) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.USUARIO
                SET estado = ?, intentos_fallidos = 0, fecha_bloqueo = NULL,
                    fecha_actualizacion = ?
                WHERE id_usuario = ?
                """, status, Timestamp.valueOf(now), idUsuario);
    }

    @Override
    public int updateLoginSuccess(long idUsuario, LocalDateTime now) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.USUARIO
                SET intentos_fallidos = 0, fecha_bloqueo = NULL, fecha_ultimo_acceso = ?, fecha_actualizacion = ?
                WHERE id_usuario = ?
                """, Timestamp.valueOf(now), Timestamp.valueOf(now), idUsuario);
    }

    @Override
    public int updateLoginFailure(long idUsuario, int failedAttempts, LocalDateTime lockedUntil) {
        if (lockedUntil == null) {
            return jdbc.update("""
                    UPDATE CERTIFICADOS.USUARIO
                    SET intentos_fallidos = ?, fecha_bloqueo = NULL, fecha_actualizacion = LOCALTIMESTAMP
                    WHERE id_usuario = ?
                    """, failedAttempts, idUsuario);
        }
        return jdbc.update("""
                UPDATE CERTIFICADOS.USUARIO
                SET intentos_fallidos = ?, fecha_bloqueo = ?, fecha_actualizacion = LOCALTIMESTAMP
                WHERE id_usuario = ?
                """, failedAttempts, Timestamp.valueOf(lockedUntil), idUsuario);
    }

    @Override
    public int resetLoginState(long idUsuario) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.USUARIO
                SET intentos_fallidos = 0, fecha_bloqueo = NULL, fecha_actualizacion = LOCALTIMESTAMP
                WHERE id_usuario = ?
                """, idUsuario);
    }

    private UserAccount withAuthorities(UserAccount base) {
        List<String> roles = jdbc.queryForList("""
                SELECT r.nombre FROM CERTIFICADOS.PERSONA_ROL pr
                JOIN CERTIFICADOS.ROL r ON r.id_rol = pr.id_rol
                WHERE pr.id_persona = ? ORDER BY r.nombre
                """, String.class, base.idPersona());
        List<String> permissions = jdbc.queryForList("""
                SELECT DISTINCT pm.codigo FROM CERTIFICADOS.PERSONA_ROL pr
                JOIN CERTIFICADOS.ROL_PERMISO rp ON rp.id_rol = pr.id_rol
                JOIN CERTIFICADOS.PERMISO pm ON pm.id_permiso = rp.id_permiso
                WHERE pr.id_persona = ? AND pm.estado = 'ACTIVO' ORDER BY pm.codigo
                """, String.class, base.idPersona());
        return new UserAccount(base.idUsuario(), base.idPersona(), base.username(), base.displayName(),
                base.email(), base.passwordHash(), base.status(), base.mustChangePassword(),
                base.failedAttempts(), base.lockedUntil(), roles, permissions);
    }

    private static UserAccount mapAccount(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp locked = rs.getTimestamp("fecha_bloqueo");
        return new UserAccount(rs.getLong("id_usuario"), rs.getLong("id_persona"),
                rs.getString("nombre_usuario"), rs.getString("nombre_completo"), rs.getString("correo"),
                rs.getString("clave_hash"), rs.getString("estado"),
                rs.getInt("requiere_cambio_clave") == 1, rs.getInt("intentos_fallidos"),
                locked == null ? null : locked.toLocalDateTime(), List.of(), List.of());
    }
}
