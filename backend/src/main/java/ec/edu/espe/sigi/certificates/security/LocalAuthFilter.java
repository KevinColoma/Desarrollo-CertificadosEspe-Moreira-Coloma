/**
 * Archivo: LocalAuthFilter.java. Modulo: certificados.
 * Aplica guardas locales (loopback, encabezados prohibidos) y bloquea rutas hasta cambiar la clave.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.config.AuthModeGuard;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class LocalAuthFilter extends OncePerRequestFilter {

    private static final String ME_PATH = "/api/v1.0/private/me";
    private static final String PASSWORD_PATH = "/api/v1.0/auth/password";
    private static final String SESSION_PATH = "/api/v1.0/auth/session";

    private final RequestMatcher protectedRequests;

    public LocalAuthFilter(RequestMatcher protectedRequests) {
        this.protectedRequests = protectedRequests;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!AuthModeGuard.isLoopbackAddress(request.getRemoteAddr()) || !hasLocalHost(request)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        if (request.getHeader("X-Mock-User") != null || request.getHeader("X-Mock-Role") != null) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        if (protectedRequests.matches(request)) {
            var principal = SecurityUtils.localPrincipal();
            if (principal.isPresent() && principal.get().mustChangePassword() && !passwordChangeAllowed(request)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean passwordChangeAllowed(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.endsWith(PASSWORD_PATH) || path.endsWith(SESSION_PATH)) {
            return "POST".equals(request.getMethod()) || "DELETE".equals(request.getMethod());
        }
        return "GET".equals(request.getMethod()) && path.endsWith(ME_PATH);
    }

    private static boolean hasLocalHost(HttpServletRequest request) {
        String host = request.getServerName();
        return "localhost".equalsIgnoreCase(host) || "[::1]".equals(host) || AuthModeGuard.isLoopbackAddress(host);
    }
}
