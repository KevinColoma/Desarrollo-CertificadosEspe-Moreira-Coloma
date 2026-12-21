package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestReadRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Puente explicito al lector 4C existente; no se registra como bean. */
public final class Sigi4cInternalRequestReadRepository implements InternalRequestReadRepository {

    private final Sigi4cInternalRequestReadAdapter adapter;

    public Sigi4cInternalRequestReadRepository(Sigi4cDataSourceConfiguration.Pools pools) {
        this(new Sigi4cInternalRequestReadAdapter(Objects.requireNonNull(pools, "pools")));
    }

    Sigi4cInternalRequestReadRepository(Sigi4cInternalRequestReadAdapter adapter) {
        this.adapter = Objects.requireNonNull(adapter, "adapter");
    }

    @Override
    public List<InternalRequestRow> findPage(long ownerId, InternalRequestSearch search) {
        Objects.requireNonNull(search, "search");
        if (search.issuedOnly()) {
            return adapter.findPage(ownerId, search.participationId(), search.offset(), search.size(), true);
        }
        return adapter.findPage(ownerId, search.participationId(), search.offset(), search.size());
    }

    @Override
    public long count(long ownerId, InternalRequestSearch search) {
        Objects.requireNonNull(search, "search");
        if (search.issuedOnly()) {
            return adapter.count(ownerId, search.participationId(), true);
        }
        return adapter.count(ownerId, search.participationId());
    }

    @Override
    public Optional<InternalRequestRow> findDetail(long ownerId, long requestId) {
        return adapter.findDetail(ownerId, requestId);
    }
}
