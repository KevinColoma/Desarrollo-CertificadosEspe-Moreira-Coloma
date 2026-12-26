/**
 * Archivo: AdminUserRepository.java. Modulo: certificados.
 * Consultas y actualizaciones JDBC del panel de usuarios, roles y permisos sobre CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminUserDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class AdminUserRepository {

    public record UserRow(long id, long personId, String personName, String identification, String email,
                          String username, String status, boolean mustChangePassword, int failedAttempts,
                          LocalDateTime lockedUntil, LocalDateTime lastAccess, List<RoleRef> roles) {
    }

    public record RoleRow(long id, String name, String description, List<Long> permissionIds) {
    }

    private static final String ROLE_ID_PARAM = "roleId";

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public AdminUserRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.named = new NamedParameterJdbcTemplate(dataSource);
    }

    public List<UserRow> findUsers() {
        Map<Long, List<RoleRef>> rolesByPerson = new HashMap<>();
        jdbc.query("""
                SELECT pr.id_persona, r.id_rol, r.nombre
                FROM CERTIFICADOS.PERSONA_ROL pr
                JOIN CERTIFICADOS.ROL r ON r.id_rol = pr.id_rol
                ORDER BY r.nombre
                """, rs -> {
            rolesByPerson.computeIfAbsent(rs.getLong(1), key -> new ArrayList<>())
                    .add(new RoleRef(rs.getLong(2), rs.getString(3)));
        });
        return jdbc.query("""
                SELECT u.id_usuario, u.id_persona, p.cedula, p.nombres || ' ' || p.apellidos AS person_name,
                       p.correo, u.nombre_usuario, u.estado, u.requiere_cambio_clave, u.intentos_fallidos,
                       u.fecha_bloqueo, u.fecha_ultimo_acceso
                FROM CERTIFICADOS.USUARIO u
                JOIN CERTIFICADOS.PERSONA p ON p.id_persona = u.id_persona
                ORDER BY u.nombre_usuario
                """, (rs, row) -> {
            long personId = rs.getLong("id_persona");
            Timestamp locked = rs.getTimestamp("fecha_bloqueo");
            Timestamp last = rs.getTimestamp("fecha_ultimo_acceso");
            return new UserRow(rs.getLong("id_usuario"), personId, rs.getString("person_name"),
                    rs.getString("cedula"), rs.getString("correo"), rs.getString("nombre_usuario"),
                    rs.getString("estado"), rs.getInt("requiere_cambio_clave") == 1,
                    rs.getInt("intentos_fallidos"), locked == null ? null : locked.toLocalDateTime(),
                    last == null ? null : last.toLocalDateTime(),
                    rolesByPerson.getOrDefault(personId, List.of()));
        });
    }

    public List<AvailablePerson> findAvailablePersons(String query) {
        String q = query == null || query.isBlank() ? "%" : "%" + query.trim().toUpperCase() + "%";
        return jdbc.query("""
                SELECT p.id_persona, p.cedula, p.nombres || ' ' || p.apellidos AS full_name, p.correo
                FROM CERTIFICADOS.PERSONA p
                WHERE NOT EXISTS (SELECT 1 FROM CERTIFICADOS.USUARIO u WHERE u.id_persona = p.id_persona)
                  AND (TRANSLATE(UPPER(p.nombres || ' ' || p.apellidos), 'ÁÉÍÓÚÜÑ', 'AEIOUUN')
                           LIKE TRANSLATE(UPPER(?), 'ÁÉÍÓÚÜÑ', 'AEIOUUN')
                       OR UPPER(p.cedula) LIKE ?)
                ORDER BY p.apellidos, p.nombres
                FETCH FIRST 30 ROWS ONLY
                """, (rs, row) -> new AvailablePerson(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4)), q, q);
    }

    public List<PermissionView> findPermissions() {
        return jdbc.query("""
                SELECT id_permiso, codigo, descripcion, estado FROM CERTIFICADOS.PERMISO
                ORDER BY codigo
                """, (rs, row) -> new PermissionView(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4)));
    }

    public List<RoleRow> findRoles() {
        Map<Long, List<Long>> permissionsByRole = new HashMap<>();
        jdbc.query("SELECT id_rol, id_permiso FROM CERTIFICADOS.ROL_PERMISO", rs -> {
            permissionsByRole.computeIfAbsent(rs.getLong(1), key -> new ArrayList<>()).add(rs.getLong(2));
        });
        return jdbc.query("""
                SELECT id_rol, nombre, descripcion FROM CERTIFICADOS.ROL ORDER BY nombre
                """, (rs, row) -> new RoleRow(rs.getLong(1), rs.getString(2), rs.getString(3),
                permissionsByRole.getOrDefault(rs.getLong(1), List.of())));
    }

    public boolean roleExists(long roleId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.ROL WHERE id_rol = ?",
                Long.class, roleId);
        return count != null && count == 1;
    }

    public boolean roleNameExists(String name) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.ROL WHERE UPPER(nombre) = ?",
                Long.class, name);
        return count != null && count > 0;
    }

    public long countRoleAssignments(long roleId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.PERSONA_ROL WHERE id_rol = ?",
                Long.class, roleId);
        return count == null ? 0 : count;
    }

    public Map<Long, Long> countAssignmentsByRole() {
        var counts = new HashMap<Long, Long>();
        jdbc.query("SELECT id_rol, COUNT(*) AS total FROM CERTIFICADOS.PERSONA_ROL GROUP BY id_rol", rs -> {
            counts.put(rs.getLong("id_rol"), rs.getLong("total"));
        });
        return counts;
    }

    public int deleteRole(long roleId) {
        jdbc.update("DELETE FROM CERTIFICADOS.ROL_PERMISO WHERE id_rol = ?", roleId);
        // El filtro NOT EXISTS evita borrar un rol que recibió personas entre la verificación y el DELETE.
        return jdbc.update("""
                DELETE FROM CERTIFICADOS.ROL r
                WHERE r.id_rol = ?
                  AND NOT EXISTS (SELECT 1 FROM CERTIFICADOS.PERSONA_ROL pr WHERE pr.id_rol = r.id_rol)
                """, roleId);
    }

    public long createRole(String name, String description) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    INSERT INTO CERTIFICADOS.ROL (nombre, descripcion) VALUES (?, ?)
                    """, new String[]{"ID_ROL"});
            ps.setString(1, name);
            ps.setString(2, description);
            return ps;
        }, keys);
        var key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("No se obtuvo el identificador del rol creado.");
        }
        return key.longValue();
    }

    public boolean permissionExists(long permissionId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.PERMISO WHERE id_permiso = ?",
                Long.class, permissionId);
        return count != null && count == 1;
    }

    public void replacePersonRoles(long personId, List<Long> roleIds) {
        var params = new MapSqlParameterSource()
                .addValue("personId", personId)
                .addValue("roleIds", roleIds);
        if (roleIds.isEmpty()) {
            named.update("DELETE FROM CERTIFICADOS.PERSONA_ROL WHERE id_persona = :personId", params);
            return;
        }
        named.update("""
                DELETE FROM CERTIFICADOS.PERSONA_ROL
                WHERE id_persona = :personId AND id_rol NOT IN (:roleIds)
                """, params);
        for (Long roleId : roleIds) {
            named.update("""
                    INSERT INTO CERTIFICADOS.PERSONA_ROL (id_persona, id_rol)
                    SELECT :personId, :roleId FROM DUAL
                    WHERE NOT EXISTS (SELECT 1 FROM CERTIFICADOS.PERSONA_ROL pr
                                      WHERE pr.id_persona = :personId AND pr.id_rol = :roleId)
                    """, new MapSqlParameterSource().addValue("personId", personId).addValue(ROLE_ID_PARAM, roleId));
        }
    }

    public void replaceRolePermissions(long roleId, List<Long> permissionIds) {
        var params = new MapSqlParameterSource()
                .addValue(ROLE_ID_PARAM, roleId)
                .addValue("permissionIds", permissionIds);
        if (permissionIds.isEmpty()) {
            named.update("DELETE FROM CERTIFICADOS.ROL_PERMISO WHERE id_rol = :roleId", params);
            return;
        }
        named.update("""
                DELETE FROM CERTIFICADOS.ROL_PERMISO
                WHERE id_rol = :roleId AND id_permiso NOT IN (:permissionIds)
                """, params);
        for (Long permissionId : permissionIds) {
            named.update("""
                    INSERT INTO CERTIFICADOS.ROL_PERMISO (id_rol, id_permiso)
                    SELECT :roleId, :permissionId FROM DUAL
                    WHERE NOT EXISTS (SELECT 1 FROM CERTIFICADOS.ROL_PERMISO rp
                                      WHERE rp.id_rol = :roleId AND rp.id_permiso = :permissionId)
                    """, new MapSqlParameterSource().addValue(ROLE_ID_PARAM, roleId)
                    .addValue("permissionId", permissionId));
        }
    }

    public boolean personAlreadyHasUser(long personId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.USUARIO WHERE id_persona = ?",
                Long.class, personId);
        return count != null && count > 0;
    }

    public boolean personExists(long personId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM CERTIFICADOS.PERSONA WHERE id_persona = ?",
                Long.class, personId);
        return count != null && count == 1;
    }
}
