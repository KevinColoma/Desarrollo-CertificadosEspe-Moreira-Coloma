/**
 * Archivo: InternalRequestCommandRepository.java. Modulo: certificados.
 * Define la persistencia del alta, separada de los repositorios de lectura.
 */
package ec.edu.espe.sigi.certificates.core.repository.requests;

import java.util.Optional;

public interface InternalRequestCommandRepository {

    boolean ownsParticipation(long ownerId, long participationId);

    Optional<PriorRequest> findPrior(long ownerId, long participationId);

    void insertRegistered(long ownerId, long participationId);

    // Una solicitud externa se representa sin datos del expediente ni del certificado.
    record PriorRequest(InternalRequestRow internalRequest) {
    }
}
