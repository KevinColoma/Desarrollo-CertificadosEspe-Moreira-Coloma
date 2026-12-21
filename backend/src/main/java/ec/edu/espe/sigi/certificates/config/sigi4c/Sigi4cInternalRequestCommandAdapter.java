
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.exception.DuplicateRequestPairException;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.jdbc.core.CallableStatementCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Persistencia del registro interno mediante la cuenta SIGI4C_REG.
 *
 * No realiza DML directo ni controla COMMIT/ROLLBACK.
 * El ensamblaje del servicio y las transacciones sera posterior.
 */
public final class Sigi4cInternalRequestCommandAdapter
        implements InternalRequestCommandRepository {

    private static final long MAX_ID = 9_999_999_999L;

    private static final String PROCEDURE =
            "{call SIGI4C_OWNER.REGISTRAR_INTERNA(?, ?)}";

    private static final Pattern PAIR_CONSTRAINT = Pattern.compile(
            "(?i)(?<![A-Z0-9_$#])\"?SIGI4C_OWNER\"?\\s*\\.\\s*"
                    + "\"?UQ_SOL_PERSONA_PART\"?(?![A-Z0-9_$#])");

    private final JdbcTemplate jdbc;

    public Sigi4cInternalRequestCommandAdapter(
            Sigi4cDataSourceConfiguration.Pools pools) {
        this(new JdbcTemplate(
                Objects.requireNonNull(pools, "pools").register()));
    }

    // Solo para pruebas aisladas, sin activar conexiones reales.
    Sigi4cInternalRequestCommandAdapter(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    @Override
    public boolean ownsParticipation(long ownerId, long participationId) {
        requireId(ownerId);
        requireId(participationId);

        Long count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM SIGI4C_OWNER.V_REG_PARTICIPACION
                WHERE id_persona = ? AND id_participacion = ?
                """, Long.class, ownerId, participationId);

        return count != null && count == 1;
    }

    @Override
    public Optional<PriorRequest> findPrior(
            long ownerId, long participationId) {

        requireId(ownerId);
        requireId(participationId);

        var rows = jdbc.query("""
                SELECT es_interna, id_solicitud, estado,
                       fecha_solicitud, id_certificado,
                       identificador, fecha_emision
                FROM SIGI4C_OWNER.V_REG_SOLICITUD_PREVIA
                WHERE id_persona = ? AND id_participacion = ?
                """, (rs, index) -> {
            int internal = rs.getInt("es_interna");

            if (internal == 0) {
                return new PriorRequest(null);
            }

            if (internal != 1) {
                throw new SQLException("Indicador de solicitud invalido.");
            }

            long requestId = rs.getLong("id_solicitud");
            if (rs.wasNull()) {
                throw new SQLException("Solicitud interna sin identificador.");
            }

            long certificateId = rs.getLong("id_certificado");
            boolean hasCertificate = !rs.wasNull();

            var certificate = hasCertificate
                    ? new InternalRequestRow.CertificateSummary(
                            certificateId,
                            rs.getString("identificador"),
                            timestamp(rs.getTimestamp("fecha_emision")))
                    : null;

            return new PriorRequest(new InternalRequestRow(
                    requestId,
                    participationId,
                    rs.getString("estado"),
                    timestamp(rs.getTimestamp("fecha_solicitud")),
                    certificate));

        }, ownerId, participationId);

        if (rows.size() > 1) {
            throw new IncorrectResultSizeDataAccessException(
                    1, rows.size());
        }

        return rows.stream().findFirst();
    }

    @Override
    public void insertRegistered(long ownerId, long participationId) {
        requireId(ownerId);
        requireId(participationId);

        try {
            jdbc.execute(connection -> {
                var call = connection.prepareCall(PROCEDURE);
                call.setLong(1, ownerId);
                call.setLong(2, participationId);
                return call;
            }, (CallableStatementCallback<Void>) call -> {
                call.execute();
                return null;
            });
        } catch (DataAccessException failure) {
            if (isPairDuplicate(failure)) {
                throw new DuplicateRequestPairException(failure);
            }
            throw failure;
        }
    }

    /**
     * Identifica solo ORA-00001 sobre la restriccion aprobada.
     * Nunca convierte otros errores de Oracle en duplicados.
     */
    static boolean isPairDuplicate(Throwable failure) {
        var pending = new ArrayDeque<Throwable>();
        var visited = Collections.newSetFromMap(
                new IdentityHashMap<Throwable, Boolean>());

        pending.add(Objects.requireNonNull(failure));

        while (!pending.isEmpty() && visited.size() < 32) {
            Throwable current = pending.removeFirst();

            if (!visited.add(current)) {
                continue;
            }

            if (current instanceof SQLException sql) {
                if (sql.getErrorCode() == 1
                        && sql.getMessage() != null
                        && PAIR_CONSTRAINT.matcher(sql.getMessage()).find()) {
                    return true;
                }

                if (sql.getNextException() != null) {
                    pending.addLast(sql.getNextException());
                }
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

    private static void requireId(long value) {
        if (value < 1 || value > MAX_ID) {
            throw new IllegalArgumentException(
                    "Identificador fuera de NUMBER(10,0).");
        }
    }
}

