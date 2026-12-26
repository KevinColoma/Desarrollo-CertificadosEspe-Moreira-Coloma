/**
 * Archivo: JdbcGroupedCertificateRepository.java. Modulo: certificados.
 * Persistencia JDBC de certificados agrupados (cabecera, snapshot HTML y elementos) en CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.io.StringReader;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcGroupedCertificateRepository implements GroupedCertificateRepository {

    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

    private final JdbcTemplate jdbc;

    public JdbcGroupedCertificateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lockOwner(long ownerId) {
        jdbc.queryForObject("SELECT id_persona FROM CERTIFICADOS.PERSONA WHERE id_persona = ? FOR UPDATE",
                Long.class, ownerId);
    }

    @Override
    public Optional<Stored> find(long ownerId, String selectionKey) {
        return jdbc.query("""
                SELECT id_certificado_grupal, identificador, html_certificado
                FROM CERTIFICADOS.CERTIFICADO_GRUPAL
                WHERE id_persona = ? AND clave_seleccion = ?
                """, (rs, index) -> new Stored(rs.getLong("id_certificado_grupal"),
                rs.getString("identificador"), rs.getString("html_certificado")), ownerId, selectionKey)
                .stream().findFirst();
    }

    @Override
    public long insert(long ownerId, String selectionKey, OffsetDateTime issuedAt) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    INSERT INTO CERTIFICADOS.CERTIFICADO_GRUPAL
                        (id_persona, clave_seleccion, fecha_emision, estado)
                    VALUES (?, ?, ?, 'EMITIDO')
                    """, new String[]{"ID_CERTIFICADO_GRUPAL"});
            ps.setLong(1, ownerId);
            ps.setString(2, selectionKey);
            ps.setTimestamp(3, Timestamp.valueOf(issuedAt.atZoneSameInstant(ZONE).toLocalDateTime()));
            return ps;
        }, keys);
        var key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("No se obtuvo el identificador del certificado agrupado.");
        }
        return key.longValue();
    }

    @Override
    public void complete(long id, long ownerId, String identifier, String html, List<Long> participationIds) {
        int updated = jdbc.update(connection -> {
            var ps = connection.prepareStatement("""
                    UPDATE CERTIFICADOS.CERTIFICADO_GRUPAL
                    SET identificador = ?, html_certificado = ?
                    WHERE id_certificado_grupal = ? AND id_persona = ?
                    """);
            ps.setString(1, identifier);
            ps.setCharacterStream(2, new StringReader(html), html.length());
            ps.setLong(3, id);
            ps.setLong(4, ownerId);
            return ps;
        });
        if (updated != 1) {
            throw new IllegalStateException("El certificado agrupado ya no está disponible.");
        }
        for (int i = 0; i < participationIds.size(); i++) {
            jdbc.update("""
                    INSERT INTO CERTIFICADOS.CERTIFICADO_GRUPAL_ITEM
                        (id_certificado_grupal, id_persona, id_participacion, posicion)
                    VALUES (?, ?, ?, ?)
                    """, id, ownerId, participationIds.get(i), i + 1);
        }
    }
}
