package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.exception.DuplicateRequestPairException;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.Clock;
import java.util.Optional;

/** Lecturas REG reales del adaptador; solo el INSERT sustituye PL/SQL en esta simulacion H2. */
final class Sigi4cSyntheticCommandRepository implements InternalRequestCommandRepository {

    private final DataSource register;
    private final JdbcTemplate jdbc;
    private final Sigi4cInternalRequestCommandAdapter oracleReads;
    private final Clock clock;

    Sigi4cSyntheticCommandRepository(DataSource register) {
        this(register, Clock.system(ZoneId.of("America/Guayaquil")));
    }

    Sigi4cSyntheticCommandRepository(DataSource register, Clock clock) {
        this.register = register;
        jdbc = new JdbcTemplate(register);
        oracleReads = new Sigi4cInternalRequestCommandAdapter(jdbc);
        this.clock = clock;
    }

    @Override
    public boolean ownsParticipation(long ownerId, long participationId) {
        requireRegistrationTransaction();
        return oracleReads.ownsParticipation(ownerId, participationId);
    }

    @Override
    public Optional<PriorRequest> findPrior(long ownerId, long participationId) {
        requireRegistrationTransaction();
        return oracleReads.findPrior(ownerId, participationId);
    }

    @Override
    public void insertRegistered(long ownerId, long participationId) {
        requireRegistrationTransaction();
        try {
            jdbc.update("""
                    INSERT INTO SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                        (id_persona, id_participacion, fecha_solicitud, estado)
                    VALUES (?, ?, ?, 'REGISTRADA')
                    """, ownerId, participationId, LocalDateTime.now(clock));
        } catch (DataIntegrityViolationException failure) {
            // Diagnostico exclusivo de H2; no es la clasificacion ORA-00001 de produccion.
            if (failure.getCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())
                    && sql.getMessage().startsWith("Unique index or primary key violation: "
                    + "\"SIGI4C_OWNER.UQ_SOL_PERSONA_PART ON SIGI4C_OWNER.SOLICITUD_CERTIFICADO(")) {
                throw new DuplicateRequestPairException(failure);
            }
            throw failure;
        }
    }

    private void requireRegistrationTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.hasResource(register)
                || !TransactionSynchronizationManager.getResourceMap().keySet().equals(java.util.Set.of(register))) {
            throw new org.springframework.transaction.IllegalTransactionStateException(
                    "Synthetic registration requires its independent H2 transaction.");
        }
    }
}
