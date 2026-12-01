/**
 * Archivo: ParticipationAccess.java. Modulo: certificados.
 * Obtiene el titular autorizado desde el contexto de seguridad del servidor.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class ParticipationAccess {

    public long requireOwnerId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof MockPrincipal actor)
                || authentication.getAuthorities().stream().noneMatch(authority ->
                        IdentityPermission.VIEW_OWN_PARTICIPATIONS.name().equals(authority.getAuthority()))) {
            throw new AccessDeniedException("Own participation access requires an authorized person.");
        }
        return actor.personId();
    }
}
