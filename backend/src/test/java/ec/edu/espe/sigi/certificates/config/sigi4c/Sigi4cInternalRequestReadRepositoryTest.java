package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cInternalRequestReadRepositoryTest {

    private final Sigi4cInternalRequestReadAdapter adapter = mock(Sigi4cInternalRequestReadAdapter.class);
    private final Sigi4cInternalRequestReadRepository repository = new Sigi4cInternalRequestReadRepository(adapter);

    @Test
    void delegatesPageWithoutChangingOwnerFilterOffsetOrRows() {
        var rows = List.of(new InternalRequestRow(9102, 8102, "REGISTRADA", null, null));
        when(adapter.findPage(7101, 8102L, 40, 20)).thenReturn(rows);
        assertThat(repository.findPage(7101, new InternalRequestSearch(8102L, 2, 20))).isSameAs(rows);
        verify(adapter).findPage(7101, 8102L, 40, 20);
        verifyNoMoreInteractions(adapter);
    }

    @Test
    void delegatesCountWithTheSameScope() {
        when(adapter.count(7101, null)).thenReturn(2L);
        assertThat(repository.count(7101, new InternalRequestSearch(null, 0, 20))).isEqualTo(2);
        verify(adapter).count(7101, null);
    }

    @Test
    void delegatesIssuedOnlyToPageAndCountBeforePagination() {
        var search = new InternalRequestSearch(null, 2, 20, true);
        when(adapter.findPage(7101, null, 40, 20, true)).thenReturn(List.of());
        when(adapter.count(7101, null, true)).thenReturn(3L);
        assertThat(repository.findPage(7101, search)).isEmpty();
        assertThat(repository.count(7101, search)).isEqualTo(3);
        verify(adapter).findPage(7101, null, 40, 20, true);
        verify(adapter).count(7101, null, true);
        verifyNoMoreInteractions(adapter);
    }

    @Test
    void delegatesDetailAndPreservesOptionalCertificateAndDate() {
        var row = new InternalRequestRow(9101, 8101, "EMITIDA",
                java.time.LocalDateTime.of(2026, 1, 2, 10, 0, 0, 123456000),
                new InternalRequestRow.CertificateSummary(9501, "SYNTHETIC", java.time.LocalDateTime.of(2026, 1, 3, 12, 0)));
        var result = Optional.of(row);
        when(adapter.findDetail(7101, 9101)).thenReturn(result);
        assertThat(repository.findDetail(7101, 9101)).isSameAs(result);
        verify(adapter).findDetail(7101, 9101);
    }

    @Test
    void preservesAnAbsentDetail() {
        when(adapter.findDetail(7101, 9201)).thenReturn(Optional.empty());
        assertThat(repository.findDetail(7101, 9201)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"page", "count", "detail"})
    void propagatesFailuresInsteadOfReturningAnEmptyResult(String operation) {
        var failure = new DataAccessResourceFailureException("Synthetic read unavailable");
        var search = new InternalRequestSearch(null, 0, 20);
        switch (operation) {
            case "page" -> {
                when(adapter.findPage(7101, null, 0, 20)).thenThrow(failure);
                assertThatThrownBy(() -> repository.findPage(7101, search)).isSameAs(failure);
            }
            case "count" -> {
                when(adapter.count(7101, null)).thenThrow(failure);
                assertThatThrownBy(() -> repository.count(7101, search)).isSameAs(failure);
            }
            default -> {
                when(adapter.findDetail(7101, 9101)).thenThrow(failure);
                assertThatThrownBy(() -> repository.findDetail(7101, 9101)).isSameAs(failure);
            }
        }
    }

    @Test
    void refusesMissingSearchInsteadOfBroadeningTheQuery() {
        assertThatThrownBy(() -> repository.findPage(7101, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> repository.count(7101, null)).isInstanceOf(NullPointerException.class);
        verifyNoInteractions(adapter);
    }
}
