/**
 * Archivo: OwnResourceAccess.java. Modulo: certificados.
 * Obtiene el titular desde el contexto de seguridad tras verificar la capacidad requerida.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Implementacion local: el titular se resuelve desde LocalPrincipal (USUARIO/PERSONA).
 * Al integrar WSO2/SIGI debera adaptarse el mapeo del principal OAuth2 al identificador de persona.
 */
@Component
public class OwnResourceAccess {

    public long requireOwnerId(IdentityPermission permission) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof LocalPrincipal actor)
                || authentication.getAuthorities().stream().noneMatch(authority ->
                        permission.name().equals(authority.getAuthority()))) {
            throw new AccessDeniedException("Own resource access requires an authorized person.");
        }
        return actor.personId();
    }
}
