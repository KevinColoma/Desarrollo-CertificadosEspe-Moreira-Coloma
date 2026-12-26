/**
 * Archivo: InternalRequestCommandService.java. Modulo: certificados.
 * Registra una solicitud propia y reconcilia duplicados en una nueva transaccion.
 */
package ec.edu.espe.sigi.certificates.core.service.requests;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.DuplicateRequestPairException;
import ec.edu.espe.sigi.certificates.core.exception.ExternalRequestConflictException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository.PriorRequest;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.CREATE_OWN_INTERNAL_REQUEST;

// Se ensambla explicitamente con el repositorio y el gestor de transacciones del entorno aislado.
public class InternalRequestCommandService {

    private final InternalRequestCommandRepository repository;
    private final OwnResourceAccess access;
    private final InternalRequestMapper mapper;
    private final TransactionTemplate registration;
    private final TransactionTemplate recovery;
    private final RegistrationContinuation continuation;

    public InternalRequestCommandService(InternalRequestCommandRepository repository, OwnResourceAccess access,
                                          InternalRequestMapper mapper, PlatformTransactionManager transactionManager) {
        this(repository, access, mapper, transactionManager, (owner, participation) -> {});
    }

    // Continuacion transaccional opt-in: hoy solo el laboratorio H2 ensambla una.
    // Los ensamblajes Oracle conservan el constructor anterior, sin emision implicita.
    public InternalRequestCommandService(InternalRequestCommandRepository repository, OwnResourceAccess access,
                                         InternalRequestMapper mapper, PlatformTransactionManager transactionManager,
                                         RegistrationContinuation continuation) {
        this.repository = repository;
        this.access = access;
        this.mapper = mapper;
        registration = transaction(transactionManager, false);
        recovery = transaction(transactionManager, true);
        this.continuation = java.util.Objects.requireNonNull(continuation, "continuation");
    }

    public Result register(long participationId) {
        long ownerId = access.requireOwnerId(CREATE_OWN_INTERNAL_REQUEST);
        try {
            return registration.execute(status -> {
                requireOwnership(ownerId, participationId);
                var prior = repository.findPrior(ownerId, participationId);
                if (prior.isPresent()) {
                    return result(prior.get(), false);
                }

                repository.insertRegistered(ownerId, participationId);
                continuation.afterNewRegistration(ownerId, participationId);
                return result(requirePrior(ownerId, participationId), true);
            });
        } catch (DuplicateRequestPairException duplicate) {
            // TransactionTemplate ya termino la transaccion fallida antes de releer.
            return recovery.execute(status -> {
                requireOwnership(ownerId, participationId);
                return result(requirePrior(ownerId, participationId), false);
            });
        }
    }

    private void requireOwnership(long ownerId, long participationId) {
        if (!repository.ownsParticipation(ownerId, participationId)) {
            throw new ResourceNotFoundException("Participación no encontrada.");
        }
    }

    private PriorRequest requirePrior(long ownerId, long participationId) {
        return repository.findPrior(ownerId, participationId).orElseThrow(() ->
                new TransientDataAccessResourceException("Could not reconcile the request for the owner and participation."));
    }

    private Result result(PriorRequest prior, boolean created) {
        if (prior.internalRequest() == null) {
            throw new ExternalRequestConflictException();
        }
        return new Result(mapper.toResponse(prior.internalRequest()), created);
    }

    private static TransactionTemplate transaction(PlatformTransactionManager manager, boolean readOnly) {
        var transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.setReadOnly(readOnly);
        return transaction;
    }

    public record Result(InternalRequestResponseDTO request, boolean created) {
    }

    @FunctionalInterface
    public interface RegistrationContinuation {
        void afterNewRegistration(long ownerId, long participationId);
    }
}
