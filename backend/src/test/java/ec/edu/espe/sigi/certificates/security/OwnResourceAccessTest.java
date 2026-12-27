/**
 * Archivo: OwnResourceAccessTest.java. Modulo: certificados.
 * Pruebas de resolucion del titular propio a partir del principal local y sus permisos.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OwnResourceAccessTest {

    private final OwnResourceAccess access = new OwnResourceAccess();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void resolvesOwnerWhenPrincipalHasPermission() {
        var principal = new LocalPrincipal("carlos.andrade", 7101L, "Carlos Andrade", "c@espe.edu.ec",
                List.of("DOCENTE"), List.of(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST.name()), false);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST.name()))));

        assertEquals(7101L, access.requireOwnerId(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST));
    }

    @Test
    void rejectsMissingAuthenticationPrincipalOrPermission() {
        assertThrows(AccessDeniedException.class,
                () -> access.requireOwnerId(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST));

        var principal = new LocalPrincipal("carlos.andrade", 7101L, "Carlos Andrade", null,
                List.of("DOCENTE"), List.of(), false);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.unauthenticated(
                principal, null));
        assertThrows(AccessDeniedException.class,
                () -> access.requireOwnerId(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST));

        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "otro", null, List.of(new SimpleGrantedAuthority(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST.name()))));
        assertThrows(AccessDeniedException.class,
                () -> access.requireOwnerId(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST));

        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("VIEW_OWN_CONTEXT"))));
        assertThrows(AccessDeniedException.class,
                () -> access.requireOwnerId(IdentityPermission.CREATE_OWN_INTERNAL_REQUEST));
    }
}
