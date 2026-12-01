/**
 * Archivo: ParticipationRequestParameters.java. Modulo: certificados.
 * Valida los parametros HTTP del listado y del detalle.
 */
package ec.edu.espe.sigi.certificates.core.controller.research;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.Direction;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.SortField;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationStatus;
import org.springframework.util.MultiValueMap;

import java.util.Set;
import java.util.regex.Pattern;

final class ParticipationRequestParameters {

    private static final Set<String> LIST_PARAMETERS = Set.of("category", "participationStatus", "page", "size", "sort");
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final long MAX_PARTICIPATION_ID = 9_999_999_999L;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private ParticipationRequestParameters() {
    }

    static ParticipationSearch search(MultiValueMap<String, String> parameters) {
        validateParameters(parameters, LIST_PARAMETERS);
        var category = enumValue(ParticipationCategory.class, parameters.getFirst("category"), "category");
        var status = enumValue(ParticipationStatus.class, parameters.getFirst("participationStatus"),
                "participationStatus");
        int page = (int) number(parameters.getFirst("page"), 0, Integer.MAX_VALUE, 0, "page");
        int size = (int) number(parameters.getFirst("size"), 1, MAX_SIZE, DEFAULT_SIZE, "size");
        String sort = parameters.getFirst("sort");
        if (sort == null) {
            return new ParticipationSearch(category, status, page, size, SortField.START_DATE, Direction.DESC);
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
        return new ParticipationSearch(category, status, page, size, field, direction);
    }

    static long participationId(String value, MultiValueMap<String, String> parameters) {
        validateParameters(parameters, Set.of());
        return number(value, 1, MAX_PARTICIPATION_ID, 0, "participationId");
    }

    private static void validateParameters(MultiValueMap<String, String> parameters, Set<String> allowed) {
        parameters.forEach((name, values) -> {
            if (!allowed.contains(name) || values.size() != 1) {
                throw new BusinessException("La solicitud contiene parámetros no permitidos o repetidos.");
            }
        });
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

    private static long number(String value, long minimum, long maximum, long defaultValue, String field) {
        if (value == null) {
            return defaultValue;
        }
        if (!DIGITS.matcher(value).matches()) {
            throw invalid(field);
        }
        try {
            long parsed = Long.parseLong(value);
            if (parsed >= minimum && parsed <= maximum) {
                return parsed;
            }
        } catch (NumberFormatException exception) {
            throw invalid(field);
        }
        throw invalid(field);
    }

    private static BusinessException invalid(String field) {
        return new BusinessException("Valor inválido para " + field + ".");
    }
}
