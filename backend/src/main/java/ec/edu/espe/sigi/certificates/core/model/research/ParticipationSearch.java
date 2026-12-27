/**
 * Archivo: ParticipationSearch.java. Modulo: certificados.
 * Transporta filtros, pagina y orden validados sin incluir al titular.
 */
package ec.edu.espe.sigi.certificates.core.model.research;

public record ParticipationSearch(
        ParticipationCategory category, ParticipationStatus status, int page, int size,
        SortField sortField, Direction direction, String query, Integer year
) {

    public enum SortField {
        START_DATE, NAME, PARTICIPATION_ID
    }

    public enum Direction {
        ASC, DESC
    }

    public long offset() {
        return (long) page * size;
    }
}
