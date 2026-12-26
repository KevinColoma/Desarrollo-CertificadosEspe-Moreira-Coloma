/**
 * Archivo: JdbcInternalRequestCommandRepository.java. Modulo: certificados.
 * Registro de solicitudes internas sobre CERTIFICADOS.SOLICITUD_CERTIFICADO con control de duplicados ORA-00001.
 */
package ec.edu.espe.sigi.certificates.core.repository.requests;

import ec.edu.espe.sigi.certificates.core.exception.DuplicateRequestPairException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

@Repository
public class JdbcInternalRequestCommandRepository implements InternalRequestCommandRepository {

    private static final Pattern PAIR_CONSTRAINT = Pattern.compile(
            "(?i)UQ_SOL_PERSONA_PART(?![A-Z0-9_$#])");

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public JdbcInternalRequestCommandRepository(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public boolean ownsParticipation(long ownerId, long participationId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.PARTICIPACION
                WHERE id_persona = ? AND id_participacion = ?
                """, Long.class, ownerId, participationId);
        return count != null && count >= 1;
    }

    @Override
    public Optional<PriorRequest> findPrior(long ownerId, long participationId) {
        var rows = jdbc.query("""
                SELECT CASE WHEN s.id_caso IS NULL THEN 1 ELSE 0 END AS es_interna,
                       CASE WHEN s.id_caso IS NULL THEN s.id_solicitud END AS id_solicitud,
                       CASE WHEN s.id_caso IS NULL THEN s.estado END AS estado,
                       CASE WHEN s.id_caso IS NULL THEN s.fecha_solicitud END AS fecha_solicitud,
                       c.id_certificado, c.identificador, c.fecha_emision
                FROM CERTIFICADOS.SOLICITUD_CERTIFICADO s
                LEFT JOIN CERTIFICADOS.CERTIFICADO c ON c.id_solicitud = s.id_solicitud AND s.id_caso IS NULL
                WHERE s.id_persona = ? AND s.id_participacion = ?
                """, (rs, index) -> {
            int internal = rs.getInt("es_interna");
            if (internal == 0) {
                return new PriorRequest(null);
            }
            if (internal != 1) {
                throw new SQLException("Indicador de solicitud inválido.");
            }
            long requestId = rs.getLong("id_solicitud");
            if (rs.wasNull()) {
                throw new SQLException("Solicitud interna sin identificador.");
            }
            long certificateId = rs.getLong("id_certificado");
            boolean hasCertificate = !rs.wasNull();
            var certificate = hasCertificate ? new InternalRequestRow.CertificateSummary(certificateId,
                    rs.getString("identificador"), timestamp(rs.getTimestamp("fecha_emision"))) : null;
            return new PriorRequest(new InternalRequestRow(requestId, participationId, rs.getString("estado"),
                    timestamp(rs.getTimestamp("fecha_solicitud")), certificate));
        }, ownerId, participationId);
        if (rows.size() > 1) {
            throw new IncorrectResultSizeDataAccessException(1, rows.size());
        }
        return rows.stream().findFirst();
    }

    @Override
    public void insertRegistered(long ownerId, long participationId) {
        try {
            jdbc.update("""
                    INSERT INTO CERTIFICADOS.SOLICITUD_CERTIFICADO
                        (id_persona, id_participacion, fecha_solicitud, estado)
                    VALUES (?, ?, ?, 'REGISTRADA')
                    """, ownerId, participationId, Timestamp.valueOf(LocalDateTime.now(clock)));
        } catch (DataIntegrityViolationException failure) {
            if (isPairDuplicate(failure)) {
                throw new DuplicateRequestPairException(failure);
            }
            throw failure;
        }
    }

    static boolean isPairDuplicate(Throwable failure) {
        var pending = new ArrayDeque<Throwable>();
        var visited = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        pending.add(Objects.requireNonNull(failure));
        while (!pending.isEmpty() && visited.size() < 32) {
            Throwable current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            if (current instanceof SQLException sql) {
                if (sql.getErrorCode() == 1 && sql.getMessage() != null
                        && PAIR_CONSTRAINT.matcher(sql.getMessage()).find()) {
                    return true;
                }
                if (sql.getNextException() != null) {
                    pending.addLast(sql.getNextException());
                }
            }
            if (current instanceof DataAccessException dataAccess && dataAccess.getMostSpecificCause() != null) {
                pending.addLast(dataAccess.getMostSpecificCause());
            }
            if (current.getCause() != null) {
                pending.addLast(current.getCause());
            }
        }
        return false;
    }

    private static LocalDateTime timestamp(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
