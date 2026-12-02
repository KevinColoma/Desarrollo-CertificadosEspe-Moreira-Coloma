/**
 * Archivo: H2InternalRequestCommandRepository.java. Modulo: certificados.
 * Implementa el registro solo para el esquema sintetico H2 en memoria.
 */
package ec.edu.espe.sigi.requestsandbox;

import ec.edu.espe.sigi.certificates.core.exception.DuplicateRequestPairException;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

final class H2InternalRequestCommandRepository implements InternalRequestCommandRepository {

    private final JdbcTemplate jdbc;
    private final ZoneId businessZone;

    H2InternalRequestCommandRepository(JdbcTemplate jdbc, ZoneId businessZone) {
        this.jdbc = jdbc;
        this.businessZone = businessZone;
    }

    @Override
    public boolean ownsParticipation(long ownerId, long participationId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM TESIS_ESPE.PARTICIPACION WHERE id_persona = ? AND id_participacion = ?)
                """, Boolean.class, ownerId, participationId));
    }

    @Override
    public Optional<PriorRequest> findPrior(long ownerId, long participationId) {
        return jdbc.query("""
                SELECT s.id_caso IS NULL AS is_internal, s.id_solicitud, s.estado, s.fecha_solicitud,
                       c.id_certificado, c.identificador, c.fecha_emision
                FROM TESIS_ESPE.SOLICITUD_CERTIFICADO s
                LEFT JOIN TESIS_ESPE.CERTIFICADO c ON c.id_solicitud = s.id_solicitud AND s.id_caso IS NULL
                WHERE s.id_persona = ? AND s.id_participacion = ?
                """, (row, index) -> {
            if (!row.getBoolean("is_internal")) {
                return new PriorRequest(null);
            }
            Long certificateId = row.getObject("id_certificado", Long.class);
            var certificate = certificateId == null ? null : new InternalRequestRow.CertificateSummary(certificateId,
                    row.getString("identificador"), row.getObject("fecha_emision", LocalDateTime.class));
            return new PriorRequest(new InternalRequestRow(row.getLong("id_solicitud"), participationId,
                    row.getString("estado"), row.getObject("fecha_solicitud", LocalDateTime.class), certificate));
        }, ownerId, participationId).stream().findFirst();
    }

    @Override
    public void insertRegistered(long ownerId, long participationId) {
        try {
            jdbc.update("""
                    INSERT INTO TESIS_ESPE.SOLICITUD_CERTIFICADO
                        (id_persona, id_participacion, fecha_solicitud, estado)
                    VALUES (?, ?, ?, 'REGISTRADA')
                    """, ownerId, participationId, LocalDateTime.now(businessZone));
        } catch (DataIntegrityViolationException failure) {
            // H2 informa el nombre del indice. Se usa un indice de respaldo con el nombre exacto de la UNIQUE.
            if (failure.getCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())
                    && sql.getMessage().startsWith("Unique index or primary key violation: "
                            + "\"TESIS_ESPE.UQ_SOL_PERSONA_PART ON TESIS_ESPE.SOLICITUD_CERTIFICADO(")) {
                throw new DuplicateRequestPairException(failure);
            }
            throw failure;
        }
    }
}
