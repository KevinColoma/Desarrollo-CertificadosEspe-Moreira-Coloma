/**
 * Archivo: LocalAuthFilterTest.java. Modulo: certificados.
 * Pruebas unitarias de guardas del filtro local: loopback, cabeceras prohibidas y bloqueo por cambio de clave.
 */
package ec.edu.espe.sigi.certificates.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LocalAuthFilterTest {

    private LocalAuthFilter filter;

    @BeforeEach
    void setUp() {
        filter = new LocalAuthFilter(new OrRequestMatcher(
                new AntPathRequestMatcher("/api/v1.0/private/**"),
                new AntPathRequestMatcher("/api/v1.0/auth/password")));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest request(String method, String uri) {
        var request = new MockHttpServletRequest(method, uri);
        request.setServletPath(uri);
        request.setContextPath("");
        request.setRemoteAddr("127.0.0.1");
        request.setServerName("localhost");
        return request;
    }

    private static void authenticate(boolean mustChangePassword) {
        var principal = new LocalPrincipal("admin", 7606L, "Administrador", null, List.of("SUPERADMIN"),
                List.of("VIEW_OWN_CONTEXT", "ADMIN_PANEL"), mustChangePassword);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    @Test
    void rejectsNonLoopbackRemoteAddress() throws Exception {
        var request = request("GET", "/api/v1.0/private/me");
        request.setRemoteAddr("10.0.0.5");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(403, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void rejectsMockIdentityHeaders() throws Exception {
        var request = request("GET", "/api/v1.0/private/me");
        request.addHeader("X-Mock-User", "admin");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(400, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void blocksPrivateRoutesUntilPasswordChange() throws Exception {
        authenticate(true);
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request("GET", "/api/v1.0/private/admin/users"), response, chain);
        assertEquals(403, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void allowsMeAndPasswordChangeWhileChangeIsPending() throws Exception {
        authenticate(true);
        var meChain = new MockFilterChain();
        filter.doFilter(request("GET", "/api/v1.0/private/me"), new MockHttpServletResponse(), meChain);
        assertNotNull(meChain.getRequest());

        var passwordChain = new MockFilterChain();
        filter.doFilter(request("POST", "/api/v1.0/auth/password"), new MockHttpServletResponse(), passwordChain);
        assertNotNull(passwordChain.getRequest());
    }

    @Test
    void allowsPrivateRoutesWhenPasswordChangeIsNotPending() throws Exception {
        authenticate(false);
        var chain = new MockFilterChain();
        filter.doFilter(request("GET", "/api/v1.0/private/me/participations"), new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
    }
}
