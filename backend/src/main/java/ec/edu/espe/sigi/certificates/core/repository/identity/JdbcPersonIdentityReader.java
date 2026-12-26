/**
 * Archivo: JdbcPersonIdentityReader.java. Modulo: certificados.
 * Lectura JDBC de identidad y roles V2 desde PERSONA/PERSONA_ROL/ROL (esquema CERTIFICADOS).
 */
package ec.edu.espe.sigi.certificates.core.repository.identity;

import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcPersonIdentityReader implements PersonIdentityReader {

    private static final long MAX_ID = 9_999_999_999L;
    private static final String SQL = """
            SELECT p.id_persona AS person_id, p.nombres AS first_names, p.apellidos AS last_names,
                   pr.id_persona AS link_person_id, pr.id_rol AS link_role_id,
                   r.id_rol AS role_id, r.nombre AS role_name
            FROM CERTIFICADOS.PERSONA p
            LEFT JOIN CERTIFICADOS.PERSONA_ROL pr ON pr.id_persona = p.id_persona
            LEFT JOIN CERTIFICADOS.ROL r ON r.id_rol = pr.id_rol
            WHERE p.id_persona = ?
            ORDER BY r.nombre, pr.id_rol
            """;

    private final JdbcTemplate jdbc;

    public JdbcPersonIdentityReader(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PersonIdentityDTO> findById(long personId) {
        requireValidId(personId);
        var rows = jdbc.query(SQL, (rs, index) -> new IdentityRow(
                id(rs, "person_id"), rs.getString("first_names"), rs.getString("last_names"),
                id(rs, "link_person_id"), id(rs, "link_role_id"), id(rs, "role_id"),
                rs.getString("role_name")), personId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        var person = rows.get(0);
        if (!Objects.equals(person.id(), personId) || !hasText(person.firstNames())
                || !hasText(person.lastNames())) {
            throw inconsistent();
        }
        List<String> roles = new ArrayList<>();
        var roleIds = new HashSet<Long>();
        var roleNames = new HashSet<String>();
        for (var row : rows) {
            if (!Objects.equals(row.id(), person.id()) || !Objects.equals(row.firstNames(), person.firstNames())
                    || !Objects.equals(row.lastNames(), person.lastNames())) {
                throw inconsistent();
            }
            if (row.linkPersonId() == null && row.linkRoleId() == null && row.roleId() == null
                    && row.roleName() == null) {
                if (rows.size() != 1) {
                    throw inconsistent();
                }
                continue;
            }
            if (!Objects.equals(row.linkPersonId(), person.id()) || row.linkRoleId() == null
                    || !Objects.equals(row.linkRoleId(), row.roleId()) || !hasText(row.roleName())
                    || !roleIds.add(row.roleId()) || !roleNames.add(row.roleName())) {
                throw inconsistent();
            }
            roles.add(row.roleName());
        }
        return Optional.of(new PersonIdentityDTO(person.id(), person.firstNames(), person.lastNames(), roles));
    }

    @Override
    public Optional<String> findDepartment(long personId) {
        requireValidId(personId);
        var values = jdbc.query("SELECT departamento FROM CERTIFICADOS.PERSONA WHERE id_persona = ?",
                (rs, index) -> rs.getString("departamento"), personId);
        if (values.isEmpty()) {
            return Optional.empty();
        }
        String department = values.get(0);
        return department == null || department.isBlank() ? Optional.empty() : Optional.of(department.trim());
    }

    private static void requireValidId(long personId) {
        if (personId < 1 || personId > MAX_ID) {
            throw new InvalidDataAccessApiUsageException("Invalid person identifier.");
        }
    }

    private static Long id(ResultSet row, String column) throws SQLException {
        BigDecimal value = row.getBigDecimal(column);
        if (value == null) {
            return null;
        }
        try {
            long id = value.longValueExact();
            if (id < 1 || id > MAX_ID) {
                throw inconsistent();
            }
            return id;
        } catch (ArithmeticException invalid) {
            throw inconsistent();
        }
    }

    private static boolean hasText(String text) {
        return text != null && !text.isBlank();
    }

    private static DataIntegrityViolationException inconsistent() {
        return new DataIntegrityViolationException("Identity data is inconsistent.");
    }

    private record IdentityRow(Long id, String firstNames, String lastNames, Long linkPersonId,
                               Long linkRoleId, Long roleId, String roleName) {
    }
}
