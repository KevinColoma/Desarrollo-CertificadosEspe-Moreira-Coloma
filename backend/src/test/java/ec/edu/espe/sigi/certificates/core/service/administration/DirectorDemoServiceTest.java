/**
 * Archivo: DirectorDemoServiceTest.java. Modulo: certificados.
 * Pruebas de validacion de filtros, dashboard y conteo filtrado de firmas pendientes.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.Dashboard;
import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.Operational;
import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.PendingFilter;
import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.Quality;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.administration.AdministrativeCaseRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.DirectorDemoRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.ExternalReviewRepository;
import ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DirectorDemoServiceTest {

    @Mock
    private DirectorDemoRepository repository;
    @Mock
    private AdministrativeCaseRepository cases;
    @Mock
    private ExternalReviewRepository reviews;
    @Mock
    private PlatformTransactionManager manager;
    private DirectorDemoService service;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(manager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(mock(TransactionStatus.class));
        service = new DirectorDemoService(repository, cases, reviews, () -> 7602L, () -> 7602L, manager,
                Clock.fixed(Instant.parse("2026-06-01T15:00:00Z"), ZoneOffset.UTC), null, () -> "CERT",
                NotificationPort.NO_OP);
    }

    @Test
    void dashboardPassesValidatedFilters() {
        var dashboard = new Dashboard(LocalDateTime.of(2026, 6, 1, 10, 0), 1, 0, 1, List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), new Operational(0, 0, 0, 0, 0, 0, 0, 0),
                new Quality(0, 0, 0, 0, 0, 0, 1));
        when(repository.dashboard(2026, "UGI")).thenReturn(dashboard);

        assertSame(dashboard, service.dashboardSummary(2026, " UGI "));
        verify(repository).dashboard(2026, "UGI");
    }

    @Test
    void dashboardRejectsInvalidYearAndDepartment() {
        assertThrows(BusinessException.class, () -> service.dashboardSummary(1999, null));
        assertThrows(BusinessException.class, () -> service.dashboardSummary(2101, null));
        assertThrows(BusinessException.class, () -> service.dashboardSummary(null, "x".repeat(151)));
    }

    @Test
    void pendingUsesTheFilteredCountAndNormalizesTheFilter() {
        var filter = new PendingFilter("Demo", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        when(repository.pending(0, 10, filter)).thenReturn(List.of());
        when(repository.pendingCount(filter)).thenReturn(3L);

        var page = service.pending(0, 10, filter);

        assertEquals(3L, page.totalElements());
        verify(repository).pendingCount(filter);
        verify(repository, never()).pendingCount();

        var trimmed = new PendingFilter("Demo", null, null);
        when(repository.pending(0, 10, trimmed)).thenReturn(List.of());
        when(repository.pendingCount(trimmed)).thenReturn(1L);
        assertEquals(1L, service.pending(0, 10, new PendingFilter("  Demo  ", null, null)).totalElements());
    }

    @Test
    void pendingRejectsInvalidPaginationAndFilters() {
        assertThrows(BusinessException.class, () -> service.pending(-1, 10, null));
        assertThrows(BusinessException.class, () -> service.pending(0, 0, null));
        assertThrows(BusinessException.class, () -> service.pending(0, 101, null));
        assertThrows(BusinessException.class,
                () -> service.pending(0, 10, new PendingFilter("x".repeat(121), null, null)));
        assertThrows(BusinessException.class, () -> service.pending(0, 10,
                new PendingFilter(null, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1))));
        verify(repository, never()).pending(anyInt(), anyInt(), any());
        verify(repository, never()).pendingCount(any());
    }
}
