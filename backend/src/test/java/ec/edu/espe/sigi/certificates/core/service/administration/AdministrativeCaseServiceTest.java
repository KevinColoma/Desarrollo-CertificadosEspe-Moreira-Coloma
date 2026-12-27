/**
 * Archivo: AdministrativeCaseServiceTest.java. Modulo: certificados.
 * Pruebas de filtros, paginacion y validacion del listado de casos administrativos.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.CaseFilter;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.administration.AdministrativeCaseRepository;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdministrativeCaseServiceTest {

    @Mock
    private AdministrativeCaseRepository repository;
    @Mock
    private AdministrativeCaseAccess access;
    @Mock
    private PlatformTransactionManager manager;
    private AdministrativeCaseService service;
    private final Scope scope = new Scope(7603L, false);

    @BeforeEach
    void setUp() {
        lenient().when(manager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(mock(TransactionStatus.class));
        lenient().when(access.readScope()).thenReturn(scope);
        service = new AdministrativeCaseService(repository, access, manager,
                Clock.fixed(Instant.parse("2026-06-01T15:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void listNormalizesAndPassesTheFilterWithTheSessionScope() {
        var from = LocalDate.of(2026, 1, 1);
        var to = LocalDate.of(2026, 12, 31);
        when(repository.list(eq(scope), eq(0), eq(20), any(CaseFilter.class))).thenReturn(List.of());
        when(repository.count(eq(scope), any(CaseFilter.class))).thenReturn(1L);

        var page = service.list(0, 20, new CaseFilter(" Demo ", "EN_REVISION", 7604L, from, to));

        assertEquals(1L, page.totalElements());
        var captor = ArgumentCaptor.forClass(CaseFilter.class);
        verify(repository).list(eq(scope), eq(0), eq(20), captor.capture());
        assertEquals("Demo", captor.getValue().query());
        assertEquals("EN_REVISION", captor.getValue().state());
        assertEquals(7604L, captor.getValue().analystId());
        assertEquals(from, captor.getValue().from());
        assertEquals(to, captor.getValue().to());
        verify(repository).count(scope, captor.getValue());
    }

    @Test
    void listWithoutFilterClearsEmptyValues() {
        when(repository.list(eq(scope), eq(0), eq(20), any(CaseFilter.class))).thenReturn(List.of());
        when(repository.count(eq(scope), any(CaseFilter.class))).thenReturn(0L);

        service.list(0, 20, new CaseFilter("  ", null, null, null, null));

        var captor = ArgumentCaptor.forClass(CaseFilter.class);
        verify(repository).list(eq(scope), eq(0), eq(20), captor.capture());
        assertEquals(new CaseFilter(null, null, null, null, null), captor.getValue());
    }

    @Test
    void listRejectsInvalidFiltersBeforeQueryingRepository() {
        assertThrows(BusinessException.class, () -> service.list(-1, 20, null));
        assertThrows(BusinessException.class, () -> service.list(0, 0, null));
        assertThrows(BusinessException.class, () -> service.list(0, 101, null));
        assertThrows(BusinessException.class, () -> service.list(0, 20,
                new CaseFilter("x".repeat(121), null, null, null, null)));
        assertThrows(BusinessException.class, () -> service.list(0, 20,
                new CaseFilter(null, "INVALIDO", null, null, null)));
        assertThrows(BusinessException.class, () -> service.list(0, 20,
                new CaseFilter(null, null, 0L, null, null)));
        assertThrows(BusinessException.class, () -> service.list(0, 20,
                new CaseFilter(null, null, null, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1))));
        verify(repository, never()).list(eq(scope), anyInt(), anyInt(), any());
        verify(repository, never()).count(eq(scope), any());
    }
}
