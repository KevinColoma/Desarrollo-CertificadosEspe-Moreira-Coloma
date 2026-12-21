/**
 * Archivo: Sigi4cGroupedCertificateRepository.java. Modulo: certificados.
 * Persistencia exclusiva H2: cabecera/snapshot y elementos con FK de titularidad.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.repository.certificates.GroupedCertificateRepository;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class Sigi4cGroupedCertificateRepository implements GroupedCertificateRepository {
    private final JdbcTemplate jdbc;

    Sigi4cGroupedCertificateRepository(DataSource source) throws java.sql.SQLException {
        try (var connection = source.getConnection()) {
            if (!"H2".equals(connection.getMetaData().getDatabaseProductName())) {
                throw new IllegalStateException("Grouped certificates require synthetic H2.");
            }
        }
        new ResourceDatabasePopulator(new ClassPathResource("requests/grouped-certificate-fixture.sql")).execute(source);
        jdbc = new JdbcTemplate(source);
    }

    @Override public void lockOwner(long ownerId) {
        jdbc.queryForObject("SELECT id_persona FROM SIGI4C_OWNER.PERSONA WHERE id_persona=? FOR UPDATE", Long.class, ownerId);
    }
    @Override public Optional<Stored> find(long ownerId, String selectionKey) {
        return jdbc.query("""
                SELECT id, identifier, html_snapshot FROM SIGI4C_OWNER.DEMO_GROUPED_CERTIFICATE
                WHERE owner_id=? AND selection_key=?
                """, (rs, index) -> new Stored(rs.getLong("id"), rs.getString("identifier"),
                rs.getString("html_snapshot")), ownerId, selectionKey).stream().findFirst();
    }
    @Override public long insert(long ownerId, String selectionKey, OffsetDateTime issuedAt) {
        return new SimpleJdbcInsert(jdbc).withSchemaName("SIGI4C_OWNER").withTableName("DEMO_GROUPED_CERTIFICATE")
                .usingColumns("owner_id", "selection_key", "issued_at").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("owner_id", ownerId, "selection_key", selectionKey,
                        "issued_at", issuedAt)).longValue();
    }
    @Override public void complete(long id, long ownerId, String identifier, String html, List<Long> ids) {
        jdbc.update("""
                UPDATE SIGI4C_OWNER.DEMO_GROUPED_CERTIFICATE SET identifier=?, html_snapshot=?
                WHERE id=? AND owner_id=?
                """, identifier, html, id, ownerId);
        for (int i = 0; i < ids.size(); i++) {
            jdbc.update("""
                    INSERT INTO SIGI4C_OWNER.DEMO_GROUPED_CERTIFICATE_ITEM
                    (certificate_id, owner_id, participation_id, position) VALUES (?, ?, ?, ?)
                    """, id, ownerId, ids.get(i), i + 1);
        }
    }
}
