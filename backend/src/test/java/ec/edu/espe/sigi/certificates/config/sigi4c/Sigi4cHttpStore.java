package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

/** Una base H2 por prueba/arranque demo, con accesos sinteticos independientes RO/REG. */
final class Sigi4cHttpStore implements AutoCloseable {

    final EmbeddedDatabase owner;
    final DataSource read;
    final DataSource register;

    Sigi4cHttpStore() throws SQLException {
        owner = new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2)
                .setName("sigi4c-http-" + UUID.randomUUID() + ";MODE=Oracle")
                .addScript("classpath:requests/sigi4c-http-fixture.sql").build();
        String url;
        try (var connection = owner.getConnection()) {
            url = connection.getMetaData().getURL() + ";IFEXISTS=TRUE";
        }
        read = new DriverManagerDataSource(url, "SYNTHETIC_RO", "");
        register = new DriverManagerDataSource(url, "SYNTHETIC_REG", "");
    }

    long countPair(long personId, long participationId) {
        return new JdbcTemplate(owner).queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                WHERE id_persona = ? AND id_participacion = ?
                """, Long.class, personId, participationId);
    }

    @Override
    public void close() {
        owner.shutdown();
    }
}
