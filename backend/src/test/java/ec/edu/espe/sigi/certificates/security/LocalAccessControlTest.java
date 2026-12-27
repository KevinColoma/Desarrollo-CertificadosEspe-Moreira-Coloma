/**
 * Archivo: LocalAccessControlTest.java. Modulo: certificados.
 * Pruebas del control RBAC local: permisos, alcances y analistas elegibles.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.Analyst;
import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocalAccessControlTest {

    @Mock
    private JdbcTemplate jdbc;

    private LocalAccessControl access;

    @BeforeEach
    void setUp() {
        access = new LocalAccessControl(jdbc);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(List<String> permissions) {
        var principal = new LocalPrincipal("analista.uno", 7603L, "Analista Uno", "a@espe.edu.ec",
                List.of("ANALISTA"), permissions, false);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    @Test
    void currentReturnsAuthenticatedPrincipal() {
        assertThrows(AccessDeniedException.class, LocalAccessControl::current);
        authenticate(List.of());
        assertEquals(7603L, LocalAccessControl.current().personId());
    }

    @Test
    void requirePermissionChecksEnumAndStringPermissions() {
        assertThrows(AccessDeniedException.class,
                () -> access.requirePermission(IdentityPermission.VIEW_OWN_CONTEXT));
        authenticate(List.of("VIEW_OWN_CONTEXT"));
        assertEquals(7603L, access.requirePermission(IdentityPermission.VIEW_OWN_CONTEXT));
        assertEquals(7603L, access.requirePermission("VIEW_OWN_CONTEXT"));
        assertThrows(AccessDeniedException.class, () -> access.requirePermission("ADMIN_PANEL"));
        assertThrows(AccessDeniedException.class,
                () -> access.requirePermission(IdentityPermission.ADMIN_PANEL));
    }

    @Test
    void readScopeDistinguishesAllAndAssignedPermissions() {
        assertThrows(AccessDeniedException.class, access::readScope);
        authenticate(List.of("VIEW_ASSIGNED_EXTERNAL_CASES"));
        var assigned = access.readScope();
        assertFalse(assigned.allCases());
        assertEquals(7603L, assigned.personId());
        authenticate(List.of("VIEW_EXTERNAL_CASES", "VIEW_ASSIGNED_EXTERNAL_CASES"));
        assertTrue(access.readScope().allCases());
        authenticate(List.of("VIEW_OWN_CONTEXT"));
        assertThrows(AccessDeniedException.class, access::readScope);
    }

    @Test
    void requireMethodsDelegateToNamedPermissions() {
        authenticate(List.of("ASSIGN_EXTERNAL_CASE", "START_ASSIGNED_EXTERNAL_CASE",
                "REVIEW_ASSIGNED_EXTERNAL_REQUEST", "DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE",
                "REGISTER_EXTERNAL_CLARIFICATION", "CLOSE_ASSIGNED_EXTERNAL_CASE"));
        assertEquals(7603L, access.requireAssigner());
        assertEquals(7603L, access.requireAnalyst());
        assertEquals(7603L, access.requireReviewer());
        assertEquals(7603L, access.requireDownloader());
        assertEquals(7603L, access.requireClarifier());
        assertEquals(7603L, access.requireCloser());
    }

    @Test
    void eligibleAnalystsQueriesActiveAnalystAccounts() {
        authenticate(List.of("ASSIGN_EXTERNAL_CASE"));
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of(new Analyst(1L, "Ana")));

        var analysts = access.eligibleAnalysts();

        assertEquals(1, analysts.size());
        assertEquals("Ana", analysts.get(0).name());
    }
}
