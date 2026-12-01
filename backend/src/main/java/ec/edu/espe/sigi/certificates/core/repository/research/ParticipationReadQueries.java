/**
 * Archivo: ParticipationReadQueries.java. Modulo: certificados.
 * Define consultas que siempre reciben el identificador del titular.
 */
package ec.edu.espe.sigi.certificates.core.repository.research;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.RelatedProject;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;

import java.util.List;
import java.util.Optional;

public interface ParticipationReadQueries {

    List<ParticipationRows.Summary> findPage(long ownerId, ParticipationSearch search);

    long count(long ownerId, ParticipationSearch search);

    Optional<ParticipationRows.Detail> findDetail(long ownerId, long participationId);

    List<ParticipationRows.Function> findFunctions(long ownerId, List<Long> participationIds);

    List<RelatedProject> findRelatedProjects(long ownerId, long participationId);
}
