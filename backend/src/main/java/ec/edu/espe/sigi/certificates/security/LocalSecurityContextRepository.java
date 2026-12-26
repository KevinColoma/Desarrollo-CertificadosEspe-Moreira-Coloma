/**
 * Archivo: LocalSecurityContextRepository.java. Modulo: certificados.
 * Carga el contexto de seguridad en cada peticion desde la sesion y la cuenta vigente en CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpRequestResponseHolder;
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.ArrayList;
import java.util.List;

public class LocalSecurityContextRepository implements SecurityContextRepository {

    private final LocalAuthService authService;

    public LocalSecurityContextRepository(LocalAuthService authService) {
        this.authService = authService;
    }

    @Override
    public SecurityContext loadContext(HttpRequestResponseHolder holder) {
        var request = holder.getRequest();
        var context = SecurityContextHolder.createEmptyContext();
        var session = request.getSession(false);
        if (session == null) {
            return context;
        }
        Object stored;
        try {
            stored = session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE);
        } catch (IllegalStateException expired) {
            return context;
        }
        if (!(stored instanceof String username)) {
            return context;
        }
        var principal = authService.findPrincipal(username);
        if (principal.isEmpty()) {
            invalidateQuietly(session);
            return context;
        }
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal.get(), null, authorities(principal.get())));
        return context;
    }

    @Override
    public void saveContext(SecurityContext context, HttpServletRequest request, HttpServletResponse response) {
        // La sesion se crea y destruye explicitamente en AuthController y en el logout.
    }

    @Override
    public boolean containsContext(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null) {
            return false;
        }
        try {
            return session.getAttribute(LocalAuthService.SESSION_ATTRIBUTE) instanceof String;
        } catch (IllegalStateException expired) {
            return false;
        }
    }

    static List<GrantedAuthority> authorities(LocalPrincipal actor) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        for (String permission : actor.permissions()) {
            authorities.add(new SimpleGrantedAuthority(permission));
        }
        for (String role : actor.roles()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        }
        return authorities;
    }

    private static void invalidateQuietly(jakarta.servlet.http.HttpSession session) {
        try {
            session.invalidate();
        } catch (IllegalStateException expired) {
            // Otra peticion ya invalido la sesion.
        }
    }
}
