/**
 * Archivo: MockPermissionExtensionTest.java. Modulo: certificados.
 * El constructor mock habitual no concede administracion aunque coincidan alias o roles.
 */
package ec.edu.espe.sigi.certificates.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class MockPermissionExtensionTest {
    @AfterEach void close() { SecurityContextHolder.clearContext(); }
    @Test void ordinaryMockDoesNotGrantDemoAdministrationFromAliasOrRecordedRoles() throws Exception {
        var actor = new MockPrincipal("director-demo", 7602, "Director", List.of("DIRECTOR_INVESTIGACION", "ADMIN"));
        var identities = mock(MockIdentityService.class);
        when(identities.resolve("director-demo")).thenReturn(Optional.of(actor));
        var request = new MockHttpServletRequest("GET", "/api/v1.0/private/me");
        request.setServerName("localhost"); request.setRemoteAddr("127.0.0.1");
        request.getSession().setAttribute(MockIdentityService.SESSION_ATTRIBUTE, new MockIdentityService.Selection("director-demo", 7602));
        new MockAuthFilter(identities, r -> true, true).doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(a -> a.getAuthority())).containsExactly("VIEW_OWN_CONTEXT");
        assertThat(MockPermissionExtension.NONE.permissionsFor(actor)).isEmpty();
    }
}
