/**
 * Archivo: MockAuthFilter.java.
 * Modulo: certificados.
 * Que hace: simula un usuario autenticado en el perfil mock.
 * Descripcion: lee X-Mock-User y X-Mock-Role; queda aislado y no se activa en produccion.
 */
package ec.edu.espe.sigi.certificates.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;


@Component
@Profile("mock")
public class MockAuthFilter extends OncePerRequestFilter {

    private static final String DEFAULT_USER = "mock.user";
    private static final String DEFAULT_ROLE = "ADMIN";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String username = headerOrDefault(request, "X-Mock-User", DEFAULT_USER);
            String rolesHeader = headerOrDefault(request, "X-Mock-Role", DEFAULT_ROLE);

            List<GrantedAuthority> authorities = Arrays.stream(rolesHeader.split(","))
                    .map(String::trim)
                    .filter(role -> !role.isBlank())
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()))
                    .map(GrantedAuthority.class::cast)
                    .toList();

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(username, null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    private String headerOrDefault(HttpServletRequest request, String header, String defaultValue) {
        String value = request.getHeader(header);
        return value != null && !value.isBlank() ? value : defaultValue;
    }
}
