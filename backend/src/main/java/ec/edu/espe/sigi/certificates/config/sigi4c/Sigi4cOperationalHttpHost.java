/**
 * Archivo: Sigi4cOperationalHttpHost.java. Modulo: certificados.
 * Orquesta autorizacion, acreditacion no-web y despues HTTP local sobre una unidad integral.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapperImpl;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.web.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Sigi4cOperationalHttpHost {
    private Sigi4cOperationalHttpHost() {}

    /** Decision externa: no define una politica institucional ni acredita criptograficamente el servidor. */
    public enum TransportDecision { UNREVIEWED, TLS_REQUIRED, TCP_LAB_EXPLICITLY_APPROVED }

    public record Approval(TransportDecision transport, String authorizationReference, String networkServerReviewReference,
                           String credentialsTimeoutsReviewReference, Instant expiresAt, String registrationReference) {
        void validate(Clock clock, String readReference) {
            require(transport == TransportDecision.TCP_LAB_EXPLICITLY_APPROVED,
                    "NO-GO: transport unknown or TLS required; TCP is not authenticated TLS.");
            require(text(authorizationReference) && text(networkServerReviewReference)
                    && text(credentialsTimeoutsReviewReference), "NO-GO: administrative reviews are incomplete.");
            require(text(readReference) && !authorizationReference.equals(readReference),
                    "Database read accreditation alone cannot authorize HTTP.");
            require(expiresAt != null && clock.instant().isBefore(expiresAt), "NO-GO: approval expired.");
            require(!writing() || (!registrationReference.equals(readReference)
                            && !registrationReference.equals(authorizationReference)),
                    "A read-only authorization cannot enable registration.");
        }
        boolean writing() { return text(registrationReference); }
    }

    /**
     * Entrada alternativa, nunca el Start-Class del JAR normal.
     * Configuracion solo desde entorno/propiedades del proceso; no lee .env ni application.properties.
     */
    public static void main(String[] args) {
        require(List.of(args).equals(List.of("--start-approved-sigi4c-lab")), "Explicit approved laboratory flag is required.");
        var env = new StandardEnvironment();
        MockIdentityCatalog catalog;
        try {
            catalog = Binder.get(env).bind("app.auth.mock", MockIdentityCatalog.class)
                    .orElseThrow(() -> new IllegalStateException("An approved server-side alias catalog is required."));
        } catch (RuntimeException failure) {
            throw new IllegalStateException("An approved server-side alias catalog is required.");
        }
        Approval approval;
        try {
            approval = new Approval(TransportDecision.valueOf(env.getRequiredProperty("sigi4c.operational.http.transport")),
                    env.getRequiredProperty("sigi4c.operational.http.authorization-reference"),
                    env.getRequiredProperty("sigi4c.operational.http.network-server-review-reference"),
                    env.getRequiredProperty("sigi4c.operational.http.credentials-timeouts-review-reference"),
                    Instant.parse(env.getRequiredProperty("sigi4c.operational.http.valid-until")),
                    env.getProperty("sigi4c.operational.http.registration-reference", ""));
        } catch (IllegalArgumentException failure) {
            throw new IllegalStateException("Incomplete operational HTTP authorization.");
        }
        var host = start(env, catalog, approval);
        org.slf4j.LoggerFactory.getLogger(Sigi4cOperationalHttpHost.class)
                .info("Approved SIGI4C laboratory listening on 127.0.0.1:{}", host.port());
    }

    public static RunningHost start(Environment input, MockIdentityCatalog catalog, Approval approval) {
        return start(input, catalog, approval, Sigi4cOperationalPreparation::prepare,
                Sigi4cOperationalWebContext::create, Clock.systemUTC(), false);
    }

    @FunctionalInterface
    interface Preparation {
        Sigi4cOperationalPreparation.ReadyServices prepare(Environment env, MockIdentityCatalog catalog,
                OwnResourceAccess access, ParticipationRowMapper portfolio, InternalRequestMapper requests,
                Sigi4cJdbcTimeouts timeouts);
    }
    @FunctionalInterface
    interface ContextFactory {
        AnnotationConfigServletWebServerApplicationContext create(ConfigurableEnvironment env, Services services,
                                                                  Gate gate, boolean writing);
    }
    record Services(MockIdentityService identities, ParticipationQueryService portfolio,
                    InternalRequestQueryService tracking, InternalRequestCommandService registration) {
        Services {
            Objects.requireNonNull(identities);
            Objects.requireNonNull(portfolio);
            Objects.requireNonNull(tracking);
            Objects.requireNonNull(registration);
        }
    }

    // Costuras de pruebas, no seleccionables por configuracion. Nunca presentar H2 como Oracle.
    static RunningHost start(Environment input, MockIdentityCatalog catalog, Approval approval, Preparation preparation,
                             ContextFactory contexts, Clock clock, boolean ephemeralPort) {
        require(input.getProperty("sigi4c.operational.http.enabled", Boolean.class, false), "Operational HTTP is disabled.");
        require("127.0.0.1".equals(input.getProperty("server.address")), "Only IPv4 loopback is accepted.");
        require(List.of(input.getActiveProfiles()).equals(List.of("mock"))
                && "mock".equals(input.getProperty("app.auth.mode"))
                && "local".equals(input.getProperty("app.environment"))
                && "none".equals(input.getProperty("server.forward-headers-strategy"))
                && !input.containsProperty("management.server.port"), "Only the isolated Mock laboratory is supported.");
        require(catalog != null && !catalog.aliases().isEmpty(), "An approved server-side alias catalog is required.");
        catalog.aliases().forEach((alias, id) -> require(alias.matches(MockIdentityCatalog.ALIAS_PATTERN)
                && id != null && id > 0 && id <= 9_999_999_999L, "Invalid server-side alias catalog."));
        Objects.requireNonNull(approval).validate(clock, input.getProperty("sigi4c.operational.authorization-reference"));
        var preparationEnvironment = Sigi4cOperationalPreparation.settings(input);
        // Las condiciones ya validadas se mantienen en el snapshot, nunca se relee un entorno mutable al conectar.
        preparationEnvironment.getPropertySources().addFirst(new MapPropertySource("consumed-preparation-authorization",
                Map.of("sigi4c.operational.enabled", "true", "sigi4c.operational.read-checks-authorized", "true",
                        "spring.main.web-application-type", "none")));
        var timeouts = Sigi4cJdbcTimeouts.from(input);
        int port;
        try {
            port = Integer.parseInt(input.getRequiredProperty("server.port"));
        } catch (IllegalArgumentException failure) {
            throw new IllegalStateException("An explicit laboratory HTTP port is required.");
        }
        require(port >= (ephemeralPort ? 0 : 1) && port <= 65535, "Invalid laboratory HTTP port.");
        String zone = input.getProperty("spring.jackson.time-zone", "America/Guayaquil");
        ZoneId.of(zone);
        var webEnvironment = webEnvironment(port, zone, catalog);
        var gate = new Gate(clock, approval.expiresAt());
        Sigi4cOperationalPreparation.ReadyServices ready = null;
        AnnotationConfigServletWebServerApplicationContext context = null;
        RunningHost running = null;
        try {
            // Solo dependencias de contrato; este contexto temporal no contiene HTTP ni persistencia.
            try (var contracts = new AnnotationConfigApplicationContext()) {
                contracts.setEnvironment(webEnvironment);
                contracts.registerBean(InternalRequestMapper.class, InternalRequestMapperImpl::new);
                contracts.refresh();
                ready = Objects.requireNonNull(preparation.prepare(preparationEnvironment, catalog, new OwnResourceAccess(),
                        new ParticipationRowMapper(), contracts.getBean(InternalRequestMapper.class), timeouts));
            }
            approval.validate(clock, preparationEnvironment.getProperty("sigi4c.operational.authorization-reference"));
            var services = new Services(ready.identities(), ready.portfolio(), ready.tracking(), ready.registration());
            // Alias aprobados deben existir en el MISMO origen acreditado, no se inventa un fallback.
            catalog.aliases().forEach((alias, id) -> {
                approval.validate(clock, preparationEnvironment.getProperty("sigi4c.operational.authorization-reference"));
                require(services.identities().resolve(alias).filter(person -> person.personId() == id).isPresent(),
                        "An approved alias has no accredited person.");
            });
            approval.validate(clock, preparationEnvironment.getProperty("sigi4c.operational.authorization-reference"));
            context = Objects.requireNonNull(contexts.create(webEnvironment, services, gate, approval.writing()));
            context.refresh(); // Tomcat solo puede aparecer despues de toda la fase anterior.
            approval.validate(clock, preparationEnvironment.getProperty("sigi4c.operational.authorization-reference"));
            running = new RunningHost(context, ready, gate);
            running.armExpiryAndShutdown();
            running.enableRequests(); // Antes, incluso durante refresh/start del conector, todas las peticiones dan 503.
            return running;
        } catch (RuntimeException | Error failure) {
            gate.accepting.set(false);
            if (running != null) {
                try { running.close(); } catch (RuntimeException | Error ignored) { }
            } else {
                if (context != null) stopContext(context);
                if (ready != null) {
                    try { ready.close(); } catch (RuntimeException | Error ignored) { }
                }
            }
            throw new IllegalStateException("SIGI4C HTTP startup failed; business HTTP remains disabled.");
        }
    }

    private static ConfigurableEnvironment webEnvironment(int port, String zone, MockIdentityCatalog catalog) {
        var properties = new LinkedHashMap<String, Object>(Map.of("app.auth.mode", "mock", "app.environment", "local",
                "server.address", "127.0.0.1", "server.port", port, "server.forward-headers-strategy", "none",
                "server.servlet.session.cookie.name", "SIGI4C_ORACLE_LAB_SESSION", "spring.jackson.time-zone", zone));
        catalog.aliases().forEach((alias, id) -> properties.put("app.auth.mock.aliases." + alias, id));
        var env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        env.getPropertySources().addFirst(new MapPropertySource("accredited-http-only", properties));
        env.setActiveProfiles("mock");
        return env; // Sin credenciales, flags de preparacion, imports o parametros reenviados.
    }

    static final class Gate implements Filter {
        final AtomicBoolean accepting = new AtomicBoolean();
        private final Clock clock;
        private final Instant expires;
        Gate(Clock clock, Instant expires) { this.clock = clock; this.expires = expires; }
        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
                throws java.io.IOException, jakarta.servlet.ServletException {
            if (!accepting.get() || !clock.instant().isBefore(expires)) {
                ((HttpServletResponse) response).setStatus(503);
                return;
            }
            chain.doFilter(request, response);
        }
    }

    public static final class RunningHost implements AutoCloseable {
        private final AnnotationConfigServletWebServerApplicationContext context;
        private final Sigi4cOperationalPreparation.ReadyServices ready;
        private final Gate gate;
        private final int port;
        private ScheduledExecutorService expiry;
        private Thread shutdownHook;
        private boolean closed;
        private RunningHost(AnnotationConfigServletWebServerApplicationContext context,
                            Sigi4cOperationalPreparation.ReadyServices ready, Gate gate) {
            this.context = context; this.ready = ready; this.gate = gate;
            this.port = context.getWebServer().getPort();
        }
        private void armExpiryAndShutdown() {
            expiry = Executors.newSingleThreadScheduledExecutor(task -> {
                var thread = new Thread(task, "sigi4c-approval-expiry");
                thread.setDaemon(true);
                return thread;
            });
            shutdownHook = new Thread(this::closeFromLifecycle, "sigi4c-http-shutdown");
            try {
                Runtime.getRuntime().addShutdownHook(shutdownHook);
                expiry.schedule(this::closeFromLifecycle, Math.max(0, Duration.between(gate.clock.instant(), gate.expires).toMillis()),
                        TimeUnit.MILLISECONDS);
            } catch (RuntimeException | Error failure) {
                expiry.shutdownNow();
                removeHook();
                throw failure;
            }
        }
        public int port() { return port; }
        private synchronized void enableRequests() {
            require(!closed && gate.clock.instant().isBefore(gate.expires), "Approval expired during HTTP startup.");
            gate.accepting.set(true);
        }
        /** Revocacion o error operativo: sin endpoint administrativo ni reconexion/fallback. */
        public void revoke() { close(); }
        private void closeFromLifecycle() {
            try {
                close();
            } catch (RuntimeException | Error failure) {
                org.slf4j.LoggerFactory.getLogger(Sigi4cOperationalHttpHost.class)
                        .error("SIGI4C shutdown encountered a resource failure; operator review is required.");
            }
        }
        @Override
        public synchronized void close() {
            if (closed) return;
            closed = true;
            gate.accepting.set(false);
            if (expiry != null) expiry.shutdownNow();
            try {
                stopContext(context); // HTTP y peticiones activas primero.
            } finally {
                try { ready.close(); } finally { removeHook(); } // Fabrica privada y luego pools.
            }
        }
        private void removeHook() {
            if (shutdownHook != null && Thread.currentThread() != shutdownHook) {
                try { Runtime.getRuntime().removeShutdownHook(shutdownHook); } catch (IllegalStateException ignored) { }
            }
        }
    }

    private static void stopContext(AnnotationConfigServletWebServerApplicationContext context) {
        try {
            context.close();
        } catch (RuntimeException | Error failure) {
            try { if (context.getWebServer() != null) context.getWebServer().stop(); } catch (RuntimeException | Error ignored) { }
        }
    }
    private static boolean text(String value) { return value != null && !value.isBlank(); }
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
