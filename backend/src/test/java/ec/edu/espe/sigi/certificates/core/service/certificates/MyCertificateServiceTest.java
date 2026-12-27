/**
 * Archivo: MyCertificateServiceTest.java. Modulo: certificados.
 * Pruebas del historial propio: titular, permiso, filtros y paginacion.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.MyCertificateDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import ec.edu.espe.sigi.certificates.core.repository.certificates.MyCertificateRepository;
import ec.edu.espe.sigi.certificates.security.LocalPrincipal;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MyCertificateServiceTest {

    private final MyCertificateRepository repository = mock(MyCertificateRepository.class);
    private final MyCertificateService service = new MyCertificateService(repository, new OwnResourceAccess());

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(String permission, List<String> permissions) {
        var principal = new LocalPrincipal("carlos.andrade", 7101L, "Carlos Andrade", "c@espe.edu.ec",
                List.of("DOCENTE"), permissions, false);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority(permission))));
    }

    @Test
    void listsOnlyCertificatesOwnedByTheAuthenticatedHolderWithFiltersAndPagination() {
        authenticate(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name(),
                List.of(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name()));
        var item = new MyCertificateDTO.Item(MyCertificateDTO.Kind.INDIVIDUAL, 9L, "CERT-2026-9",
                LocalDateTime.of(2026, 6, 1, 10, 0), 8101L, 9101L, null);
        when(repository.countByOwner(eq(7101L), any())).thenReturn(11L);
        when(repository.findByOwner(eq(7101L), any())).thenReturn(List.of(item));

        var page = service.list(1, 10, "individual", " cert ", 2026);

        assertEquals(List.of(item), page.items());
        assertEquals(1, page.page());
        assertEquals(10, page.size());
        assertEquals(11L, page.totalElements());
        assertEquals(2L, page.totalPages());
        ArgumentCaptor<MyCertificateRepository.Search> search =
                ArgumentCaptor.forClass(MyCertificateRepository.Search.class);
        verify(repository).findByOwner(eq(7101L), search.capture());
        assertEquals(MyCertificateDTO.Kind.INDIVIDUAL, search.getValue().kind());
        assertEquals("cert", search.getValue().query());
        assertEquals(2026, search.getValue().year());
        assertEquals(1, search.getValue().page());
        assertEquals(10, search.getValue().size());
    }

    @Test
    void rejectsInvalidFiltersBeforeQueryingTheRepository() {
        authenticate(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name(),
                List.of(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name()));
        assertThrows(BusinessException.class, () -> service.list(-1, 10, null, null, null));
        assertThrows(BusinessException.class, () -> service.list(0, 0, null, null, null));
        assertThrows(BusinessException.class, () -> service.list(0, 101, null, null, null));
        assertThrows(BusinessException.class, () -> service.list(0, 10, "OTRO", null, null));
        assertThrows(BusinessException.class, () -> service.list(0, 10, null, "x".repeat(101), null));
        assertThrows(BusinessException.class, () -> service.list(0, 10, null, null, 1999));
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsListingWithoutPermissionOrAuthentication() {
        authenticate("VIEW_OTHER", List.of("VIEW_OTHER"));
        assertThrows(AccessDeniedException.class, () -> service.list(0, 10, null, null, null));
        verifyNoInteractions(repository);

        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> service.list(0, 10, null, null, null));
        verifyNoInteractions(repository);
    }
}
