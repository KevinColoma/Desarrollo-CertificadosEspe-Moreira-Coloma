package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;

/** Identidad y roles V2 por RO, sin autorizacion ni registro automatico como bean. */
public final class Sigi4cIdentityReadAdapter implements PersonIdentityReader {

    private static final long MAX_ID = 9_999_999_999L;
    private static final String SQL = """
            SELECT p.ID_PERSONA AS PERSON_ID, p.NOMBRES AS FIRST_NAMES, p.APELLIDOS AS LAST_NAMES,
                   pr.ID_PERSONA AS LINK_PERSON_ID, pr.ID_ROL AS LINK_ROLE_ID,
                   r.ID_ROL AS ROLE_ID, r.NOMBRE AS ROLE_NAME
            FROM SIGI4C_OWNER.PERSONA p
            LEFT JOIN SIGI4C_OWNER.PERSONA_ROL pr ON pr.ID_PERSONA = p.ID_PERSONA
            LEFT JOIN SIGI4C_OWNER.ROL r ON r.ID_ROL = pr.ID_ROL
            WHERE p.ID_PERSONA = ?
            ORDER BY r.NOMBRE, pr.ID_ROL
            """;

    private final JdbcTemplate jdbc;

    public Sigi4cIdentityReadAdapter(Sigi4cDataSourceConfiguration.Pools pools) {
        this(Objects.requireNonNull(pools, "pools").read());
    }

    // Solo para pruebas locales. El constructor publico conserva el acceso protegido Pools.read().
    Sigi4cIdentityReadAdapter(DataSource readDataSource) {
        jdbc = new JdbcTemplate(Objects.requireNonNull(readDataSource, "readDataSource"));
    }

    @Override
    public Optional<PersonIdentityDTO> findById(long personId) {
        if (personId < 1 || personId > MAX_ID) {
            throw new InvalidDataAccessApiUsageException("Invalid SIGI4C person identifier.");
        }
        var rows = jdbc.query(SQL, (rs, index) -> new IdentityRow(
                id(rs, "PERSON_ID"), rs.getString("FIRST_NAMES"), rs.getString("LAST_NAMES"),
                id(rs, "LINK_PERSON_ID"), id(rs, "LINK_ROLE_ID"), id(rs, "ROLE_ID"), rs.getString("ROLE_NAME")),
                personId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }

        var person = rows.get(0);
        if (!Objects.equals(person.id(), personId) || !hasText(person.firstNames()) || !hasText(person.lastNames())) {
            throw inconsistent();
        }
        var roles = new ArrayList<String>();
        var roleIds = new HashSet<Long>();
        var roleNames = new HashSet<String>();
        for (var row : rows) {
            if (!Objects.equals(row.id(), person.id()) || !Objects.equals(row.firstNames(), person.firstNames())
                    || !Objects.equals(row.lastNames(), person.lastNames())) {
                throw inconsistent();
            }
            if (row.linkPersonId() == null && row.linkRoleId() == null && row.roleId() == null && row.roleName() == null) {
                // LEFT JOIN sin relaciones: persona existente y lista de roles vacia, nunca un rol por defecto.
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
        if (personId < 1 || personId > MAX_ID) {
            throw new InvalidDataAccessApiUsageException("Invalid SIGI4C person identifier.");
        }
        var values = jdbc.query("SELECT DEPARTAMENTO FROM SIGI4C_OWNER.PERSONA WHERE ID_PERSONA = ?",
                (rs, index) -> rs.getString("DEPARTAMENTO"), personId);
        if (values.isEmpty()) {
            return Optional.empty();
        }
        String department = values.get(0);
        return department == null || department.isBlank() ? Optional.empty() : Optional.of(department.trim());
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
        // No adjuntar filas, identificadores, nombres ni roles al diagnostico publico.
        return new DataIntegrityViolationException("SIGI4C identity data is inconsistent.");
    }

    private record IdentityRow(Long id, String firstNames, String lastNames, Long linkPersonId,
                               Long linkRoleId, Long roleId, String roleName) {
    }
}
