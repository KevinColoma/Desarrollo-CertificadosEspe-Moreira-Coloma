/**
 * Archivo: Sigi4cSyntheticIssuanceRepository.java. Modulo: certificados.
 * DML exclusivamente H2 para el registro tecnico del certificado y su estado.
 * Exige la misma transaccion REG del alta; no puede ensamblarse como lector Oracle.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Set;

final class Sigi4cSyntheticIssuanceRepository {
    private final DataSource source;
    private final JdbcTemplate jdbc;

    Sigi4cSyntheticIssuanceRepository(DataSource source) throws SQLException {
        try (var connection = source.getConnection()) {
            if (!"H2".equals(connection.getMetaData().getDatabaseProductName())) {
                throw new IllegalStateException("Synthetic issuance requires H2.");
            }
        }
        this.source = source;
        this.jdbc = new JdbcTemplate(source);
    }

    boolean hasConsistentTarget(long owner, long participation) {
        requireTransaction();
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.PARTICIPACION p
                LEFT JOIN SIGI4C_OWNER.PROYECTO_INVESTIGACION pr ON pr.id_proyecto=p.id_proyecto
                LEFT JOIN SIGI4C_OWNER.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad=p.id_actividad
                WHERE p.id_persona=? AND p.id_participacion=? AND (
                  (p.id_proyecto IS NOT NULL AND p.id_actividad IS NULL AND pr.nombre IS NOT NULL)
                  OR (p.id_proyecto IS NULL AND p.id_actividad IS NOT NULL AND a.nombre IS NOT NULL AND (
                    (a.categoria='LIBRO' AND EXISTS (SELECT 1 FROM SIGI4C_OWNER.LIBRO x WHERE x.id_actividad=a.id_actividad))
                    OR (a.categoria='PUBLICACION' AND EXISTS (SELECT 1 FROM SIGI4C_OWNER.PUBLICACION x WHERE x.id_actividad=a.id_actividad))
                    OR (a.categoria='GRUPO' AND EXISTS (SELECT 1 FROM SIGI4C_OWNER.GRUPO_INVESTIGACION x WHERE x.id_actividad=a.id_actividad))
                    OR (a.categoria='RED' AND EXISTS (SELECT 1 FROM SIGI4C_OWNER.RED_INVESTIGACION x WHERE x.id_actividad=a.id_actividad))
                  )) )
                """, Long.class, owner, participation) == 1L;
    }

    void insertCertificate(long requestId, String identifier, LocalDateTime issuedAt) {
        requireTransaction();
        if (jdbc.update("""
                INSERT INTO SIGI4C_OWNER.CERTIFICADO (id_solicitud, identificador, fecha_emision)
                VALUES (?, ?, ?)
                """, requestId, identifier, issuedAt) != 1) throw new IllegalStateException("Synthetic certificate was not inserted.");
    }

    void markIssued(long owner, long requestId) {
        requireTransaction();
        if (jdbc.update("""
                UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado='EMITIDA'
                WHERE id_solicitud=? AND id_persona=? AND id_caso IS NULL AND estado='REGISTRADA'
                """, requestId, owner) != 1) throw new IllegalStateException("Synthetic request state was not updated.");
    }

    private void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.getResourceMap().keySet().equals(Set.of(source))) {
            throw new IllegalStateException("Synthetic issuance requires the existing registration transaction.");
        }
    }
}
