
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * Busca personas en SIGI4C mediante una conexion RO protegida.
 *
 * No autentica usuarios ni decide si un atributo WSO2 es confiable.
 * Esa comprobacion corresponde a una capa de identidad separada.
 *
 * No se registra automaticamente como bean de Spring.
 */
public final class Sigi4cPersonLookup {

    public enum Identifier {
        CEDULA,
        ID_DOCENTE
    }

    private final JdbcTemplate jdbc;

    public Sigi4cPersonLookup(
            Sigi4cDataSourceConfiguration.Pools pools) {
        this(Objects.requireNonNull(pools, "pools").read());
    }

    // Constructor para pruebas locales.
    Sigi4cPersonLookup(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(
                Objects.requireNonNull(dataSource, "dataSource"));
    }

    public OptionalLong findPersonId(
            Identifier identifier,
            String value) {

        Objects.requireNonNull(identifier, "identifier");
        validate(identifier, value);

        String sql = switch (identifier) {
            case CEDULA -> """
                    SELECT ID_PERSONA
                    FROM SIGI4C_OWNER.PERSONA
                    WHERE CEDULA = ?
                    FETCH FIRST 2 ROWS ONLY
                    """;

            case ID_DOCENTE -> """
                    SELECT ID_PERSONA
                    FROM SIGI4C_OWNER.PERSONA
                    WHERE ID_DOCENTE = ?
                    FETCH FIRST 2 ROWS ONLY
                    """;
        };

        List<Long> matches = jdbc.query(
                sql,
                (rs, rowNum) -> rs.getLong("ID_PERSONA"),
                value);

        if (matches.size() > 1) {
            throw new IncorrectResultSizeDataAccessException(
                    1, matches.size());
        }

        if (matches.isEmpty()) {
            return OptionalLong.empty();
        }

        long personId = matches.get(0);

        if (personId <= 0) {
            throw new SecurityException(
                    "Identidad de persona invalida.");
        }

        return OptionalLong.of(personId);
    }

    private static void validate(
            Identifier identifier,
            String value) {

        int maximumLength = switch (identifier) {
            case CEDULA -> 20;
            case ID_DOCENTE -> 50;
        };

        if (value == null
                || value.isBlank()
                || !value.equals(value.trim())
                || value.length() > maximumLength) {

            throw new IllegalArgumentException(
                    "Identificador de persona invalido.");
        }
    }
}

