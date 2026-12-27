/**
 * Archivo: LocalAccessControl.java. Modulo: certificados.
 * Politica RBAC local: traduce permisos efectivos de la sesion a las capacidades de los servicios.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.Analyst;
import ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess;
import ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupAccess;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewAccess;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

public class LocalAccessControl implements AdministrativeCaseAccess, ExternalReviewAccess,
        AdministrativeFollowupAccess {

    private static final String SESSION_REQUIRED = "Se requiere una sesión autenticada.";

    private final JdbcTemplate jdbc;

    public LocalAccessControl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static LocalPrincipal current() {
        return SecurityUtils.localPrincipal()
                .orElseThrow(() -> new AccessDeniedException(SESSION_REQUIRED));
    }

    public long requirePermission(IdentityPermission permission) {
        var principal = SecurityUtils.localPrincipal()
                .orElseThrow(() -> new AccessDeniedException(SESSION_REQUIRED));
        if (!principal.hasPermission(permission.name())) {
            throw new AccessDeniedException("Permiso requerido: " + permission.name());
        }
        return principal.personId();
    }

    public long requirePermission(String permission) {
        var principal = SecurityUtils.localPrincipal()
                .orElseThrow(() -> new AccessDeniedException(SESSION_REQUIRED));
        if (!principal.hasPermission(permission)) {
            throw new AccessDeniedException("Permiso requerido: " + permission);
        }
        return principal.personId();
    }

    @Override
    public Scope readScope() {
        var principal = SecurityUtils.localPrincipal()
                .orElseThrow(() -> new AccessDeniedException(SESSION_REQUIRED));
        if (principal.hasPermission(VIEW_ALL)) {
            return new Scope(principal.personId(), true);
        }
        if (principal.hasPermission(VIEW_ASSIGNED)) {
            return new Scope(principal.personId(), false);
        }
        throw new AccessDeniedException("No tiene permiso para consultar casos.");
    }

    @Override
    public long requireAssigner() {
        return requirePermission(ASSIGN);
    }

    @Override
    public long requireAnalyst() {
        return requirePermission(START);
    }

    @Override
    public List<Analyst> eligibleAnalysts() {
        requireAssigner();
        return jdbc.query("""
                SELECT DISTINCT p.id_persona, p.nombres || ' ' || p.apellidos
                FROM CERTIFICADOS.PERSONA p
                JOIN CERTIFICADOS.PERSONA_ROL pr ON pr.id_persona = p.id_persona
                JOIN CERTIFICADOS.ROL r ON r.id_rol = pr.id_rol
                WHERE r.nombre = 'ANALISTA'
                  AND EXISTS (SELECT 1 FROM CERTIFICADOS.USUARIO u
                              WHERE u.id_persona = p.id_persona AND u.estado = 'ACTIVO')
                ORDER BY 2
                """, (rs, row) -> new Analyst(rs.getLong(1), rs.getString(2)));
    }

    @Override
    public long requireReviewer() {
        return requirePermission(REVIEW);
    }

    @Override
    public long requireDownloader() {
        return requirePermission(DOWNLOAD);
    }

    @Override
    public long requireClarifier() {
        return requirePermission(CLARIFY);
    }

    @Override
    public long requireCloser() {
        return requirePermission(CLOSE);
    }
}
