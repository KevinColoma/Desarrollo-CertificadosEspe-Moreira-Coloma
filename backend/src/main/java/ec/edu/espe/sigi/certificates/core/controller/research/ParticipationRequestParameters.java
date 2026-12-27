/**
 * Archivo: ParticipationRequestParameters.java. Modulo: certificados.
 * Valida los parametros HTTP del listado y del detalle.
 */
package ec.edu.espe.sigi.certificates.core.controller.research;

import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.Direction;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.SortField;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationStatus;
import org.springframework.util.MultiValueMap;

import java.util.Set;

import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.invalid;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.oracleId;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.page;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.size;
import static ec.edu.espe.sigi.certificates.core.controller.ReadRequestParameters.validateParameters;

final class ParticipationRequestParameters {

    private static final String CATEGORY_PARAM = "category";
    private static final String STATUS_PARAM = "participationStatus";
    private static final Set<String> LIST_PARAMETERS = Set.of(CATEGORY_PARAM, STATUS_PARAM, "page", "size",
            "sort", "q", "year");

    private ParticipationRequestParameters() {
    }

    static ParticipationSearch search(MultiValueMap<String, String> parameters) {
        validateParameters(parameters, LIST_PARAMETERS);
        var category = enumValue(ParticipationCategory.class, parameters.getFirst(CATEGORY_PARAM), CATEGORY_PARAM);
        var status = enumValue(ParticipationStatus.class, parameters.getFirst(STATUS_PARAM),
                STATUS_PARAM);
        int page = page(parameters);
        int size = size(parameters);
        String query = parameters.getFirst("q");
        if (query != null) {
            query = query.trim();
            if (query.isEmpty()) {
                query = null;
            } else if (query.length() > 100) {
                throw invalid("q");
            }
        }
        String rawYear = parameters.getFirst("year");
        Integer year = null;
        if (rawYear != null) {
            if (!rawYear.trim().matches("\\d{4}")) {
                throw invalid("year");
            }
            int parsed = Integer.parseInt(rawYear.trim());
            if (parsed < 2000 || parsed > 2100) {
                throw invalid("year");
            }
            year = parsed;
        }
        String sort = parameters.getFirst("sort");
        if (sort == null) {
            return new ParticipationSearch(category, status, page, size, SortField.START_DATE, Direction.DESC,
                    query, year);
        }
        String[] parts = sort.split(",", -1);
        if (parts.length != 2) {
            throw invalid("sort");
        }
        SortField field = switch (parts[0]) {
            case "startDate" -> SortField.START_DATE;
            case "name" -> SortField.NAME;
            case "participationId" -> SortField.PARTICIPATION_ID;
            default -> throw invalid("sort");
        };
        Direction direction = switch (parts[1]) {
            case "asc" -> Direction.ASC;
            case "desc" -> Direction.DESC;
            default -> throw invalid("sort");
        };
        return new ParticipationSearch(category, status, page, size, field, direction, query, year);
    }

    static long participationId(String value, MultiValueMap<String, String> parameters) {
        validateParameters(parameters, Set.of());
        return oracleId(value, "participationId");
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value, String field) {
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            throw invalid(field);
        }
    }
}
