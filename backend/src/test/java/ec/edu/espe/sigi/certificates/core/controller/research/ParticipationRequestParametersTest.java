/**
 * Archivo: ParticipationRequestParametersTest.java. Modulo: certificados.
 * Pruebas de validacion de los parametros HTTP del portafolio propio.
 */
package ec.edu.espe.sigi.certificates.core.controller.research;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.Direction;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.SortField;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ParticipationRequestParametersTest {

    private static MultiValueMap<String, String> params(String... entries) {
        MultiValueMap<String, String> map = new LinkedMultiValueMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.add(entries[index], entries[index + 1]);
        }
        return map;
    }

    @Test
    void parsesTextAndYearFiltersWithPagingAndSort() {
        var search = ParticipationRequestParameters.search(params(
                "category", "PUBLICACION", "participationStatus", "COMPLETADA",
                "page", "1", "size", "10", "sort", "name,asc", "q", "  proyecto  ", "year", "2025"));

        assertEquals(ParticipationCategory.PUBLICACION, search.category());
        assertEquals(ParticipationStatus.COMPLETADA, search.status());
        assertEquals(1, search.page());
        assertEquals(10, search.size());
        assertEquals(SortField.NAME, search.sortField());
        assertEquals(Direction.ASC, search.direction());
        assertEquals("proyecto", search.query());
        assertEquals(2025, search.year());
    }

    @Test
    void clearsBlankQueryAndAcceptsMissingYear() {
        var search = ParticipationRequestParameters.search(params("q", "   "));
        assertEquals(null, search.query());
        assertEquals(null, search.year());
        assertEquals(0, search.page());
        assertEquals(20, search.size());
    }

    @Test
    void rejectsInvalidQueryYearOrUnknownParameters() {
        assertThrows(BusinessException.class, () -> ParticipationRequestParameters.search(params("q", "x".repeat(101))));
        assertThrows(BusinessException.class, () -> ParticipationRequestParameters.search(params("year", "99")));
        assertThrows(BusinessException.class, () -> ParticipationRequestParameters.search(params("year", "1999")));
        assertThrows(BusinessException.class, () -> ParticipationRequestParameters.search(params("year", "abc")));
        assertThrows(BusinessException.class, () -> ParticipationRequestParameters.search(params("desconocido", "1")));
        assertThrows(BusinessException.class, () -> ParticipationRequestParameters.search(params("page", "1", "page", "2")));
        assertThrows(BusinessException.class, () -> ParticipationRequestParameters.search(params("sort", "name,asc,extra")));
    }
}
