/**
 * Archivo: MockAuthFilter.java.
 * Modulo: certificados.
 * Reconstruye el contexto local desde la sesion y la identidad vigente en Oracle.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.config.AuthModeGuard;
import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


@RequiredArgsConstructor
public class MockAuthFilter extends OncePerRequestFilter {

    private final MockIdentityService identities;
    private final RequestMatcher privateApi;
    private final boolean registrationAvailable;
    private final MockPermissionExtension permissionExtension;

    public MockAuthFilter(MockIdentityService identities, RequestMatcher privateApi, boolean registrationAvailable) {
        this(identities, privateApi, registrationAvailable, MockPermissionExtension.NONE);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (!AuthModeGuard.isLoopbackAddress(request.getRemoteAddr()) || !hasLocalHost(request)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        if (request.getHeader("X-Mock-User") != null || request.getHeader("X-Mock-Role") != null) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        if (privateApi.matches(request)) {
            try {
                restoreAuthentication(request.getSession(false));
            } catch (DataAccessException | TransactionException exception) {
                response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private void restoreAuthentication(HttpSession session) {
        if (session == null) {
            return;
        }
        Object stored;
        try {
            stored = session.getAttribute(MockIdentityService.SESSION_ATTRIBUTE);
        } catch (IllegalStateException expired) {
            return;
        }
        if (!(stored instanceof MockIdentityService.Selection selection)) {
            return;
        }

        var principal = identities.resolve(selection.alias())
                .filter(identity -> identity.personId() == selection.personId());
        if (principal.isEmpty()) {
            try {
                session.invalidate();
            } catch (IllegalStateException expired) {
                // Otra peticion ya invalido la sesion.
            }
            return;
        }

        MockPrincipal actor = principal.get();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                actor, null, authorities(actor)));
        SecurityContextHolder.setContext(context);
    }

    private List<GrantedAuthority> authorities(MockPrincipal actor) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority(IdentityPermission.VIEW_OWN_CONTEXT.name()));
        // Politica provisional del piloto para las consultas propias del docente.
        if (actor.roles().contains("DOCENTE")) {
            authorities.add(new SimpleGrantedAuthority(IdentityPermission.VIEW_OWN_PARTICIPATIONS.name()));
            authorities.add(new SimpleGrantedAuthority(IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS.name()));
            if (registrationAvailable) {
                authorities.add(new SimpleGrantedAuthority(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST.name()));
            }
        }
        permissionExtension.permissionsFor(actor).stream()
                .map(SimpleGrantedAuthority::new).forEach(authorities::add);
        return authorities;
    }

    private static boolean hasLocalHost(HttpServletRequest request) {
        String host = request.getServerName();
        return "localhost".equalsIgnoreCase(host) || "[::1]".equals(host) || AuthModeGuard.isLoopbackAddress(host);
    }
}
