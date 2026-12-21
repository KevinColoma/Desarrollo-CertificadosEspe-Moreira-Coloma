/**
 * Archivo: Sigi4cDemoAdministrativePolicy.java. Modulo: certificados.
 * Capacidades tecnicas provisionales: solo host H2 explicitamente ensamblado.
 * No expone endpoints; el alcance por caso se comprueba en los servicios/repositorios.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.security.MockPermissionExtension;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import org.springframework.core.env.Environment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Sigi4cDemoAdministrativePolicy implements MockPermissionExtension {
    enum Permission {
        REGISTER_EXTERNAL_CASE,
        REGISTER_EXTERNAL_CLARIFICATION,
        VIEW_EXTERNAL_CASES,
        ASSIGN_EXTERNAL_CASE,
        VIEW_ASSIGNED_EXTERNAL_CASES,
        START_ASSIGNED_EXTERNAL_CASE,
        REVIEW_ASSIGNED_EXTERNAL_REQUEST,
        DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE,
        CLOSE_ASSIGNED_EXTERNAL_CASE,
        CONFIRM_EXTERNAL_SIGNATURE,
        VIEW_DIRECTOR_DASHBOARD
    }

    private record Binding(long personId, String role, List<Permission> permissions) {}
    private final boolean groupedCertificatesEnabled;
    private static final List<Permission> ANALYST = List.of(Permission.VIEW_ASSIGNED_EXTERNAL_CASES,
            Permission.START_ASSIGNED_EXTERNAL_CASE,
            Permission.REVIEW_ASSIGNED_EXTERNAL_REQUEST, Permission.DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE,
            Permission.CLOSE_ASSIGNED_EXTERNAL_CASE);
    private static final Map<String, Binding> BINDINGS = Map.of(
            "director-demo", new Binding(7602, "DIRECTOR_INVESTIGACION",
                    List.of(Permission.VIEW_EXTERNAL_CASES, Permission.ASSIGN_EXTERNAL_CASE,
                            Permission.REGISTER_EXTERNAL_CASE,Permission.REGISTER_EXTERNAL_CLARIFICATION)),
            "analista-uno", new Binding(7603, "ANALISTA", ANALYST),
            "analista-dos", new Binding(7604, "ANALISTA", ANALYST));

    Sigi4cDemoAdministrativePolicy(Environment env, DataSource source, MockIdentityCatalog catalog) throws SQLException {
        groupedCertificatesEnabled = env.getProperty("certificates.technical-pdf.enabled", Boolean.class, false);
        Set<String> profiles = Set.of(env.getActiveProfiles());
        if (!(profiles.equals(Set.of("mock")) || profiles.equals(Set.of("mock", "synthetic-pdf")))
                || !env.getProperty("sigi4c.demo.enabled", Boolean.class, false)
                || !env.getProperty("certificates.demo-administration.enabled", Boolean.class, false)
                || !"false".equals(env.getProperty("sigi4c.enabled"))
                || !"mock".equals(env.getProperty("app.auth.mode"))
                || !"local".equals(env.getProperty("app.environment"))
                || !"127.0.0.1".equals(env.getProperty("server.address"))
                || !"none".equals(env.getProperty("server.forward-headers-strategy"))) {
            throw new IllegalStateException("Administrative demo capabilities require the isolated H2 host.");
        }
        if (catalog.aliases().containsValue(7701L) || BINDINGS.entrySet().stream()
                .anyMatch(entry -> !Long.valueOf(entry.getValue().personId()).equals(catalog.aliases().get(entry.getKey())))) {
            throw new IllegalStateException("Administrative demo alias bindings do not match the closed catalog.");
        }
        try (var connection = source.getConnection()) {
            if (!"H2".equals(connection.getMetaData().getDatabaseProductName())) {
                throw new IllegalStateException("Administrative demo capabilities require H2.");
            }
        }
    }

    @Override public List<String> permissionsFor(MockPrincipal actor) {
        if (actor == null) return List.of();
        if (groupedCertificatesEnabled && actor.roles().contains("DOCENTE")) {
            return List.of("GENERATE_OWN_GROUPED_CERTIFICATE");
        }
        var binding = BINDINGS.get(actor.alias());
        if (binding == null || binding.personId() != actor.personId() || !actor.roles().contains(binding.role())) {
            return List.of();
        }
        if (groupedCertificatesEnabled) {
            if ("director-demo".equals(actor.alias()))
                return List.of(Permission.CONFIRM_EXTERNAL_SIGNATURE.name(), Permission.VIEW_DIRECTOR_DASHBOARD.name());
            return java.util.stream.Stream.concat(ANALYST.stream(),
                    java.util.stream.Stream.of(Permission.REGISTER_EXTERNAL_CASE, Permission.REGISTER_EXTERNAL_CLARIFICATION))
                    .map(Enum::name).toList();
        }
        return binding.permissions().stream().map(Enum::name).toList();
    }

    // Guard de capacidad; no sustituye la comprobacion de asignacion del caso.
    long require(Permission permission) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof MockPrincipal actor)
                || !permissionsFor(actor).contains(permission.name())
                || authentication.getAuthorities().stream().noneMatch(a -> permission.name().equals(a.getAuthority()))) {
            throw new AccessDeniedException("Administrative demo capability is required.");
        }
        return actor.personId();
    }
}
