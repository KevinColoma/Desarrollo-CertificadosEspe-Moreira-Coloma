package ec.edu.espe.sigi.certificates.core.repository.requests;

import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;

import java.util.List;
import java.util.Optional;

/** Puerto de seguimiento propio, independiente de JPA y del esquema de persistencia. */
public interface InternalRequestReadRepository {

    List<InternalRequestRow> findPage(long ownerId, InternalRequestSearch search);

    long count(long ownerId, InternalRequestSearch search);

    Optional<InternalRequestRow> findDetail(long ownerId, long requestId);
}
