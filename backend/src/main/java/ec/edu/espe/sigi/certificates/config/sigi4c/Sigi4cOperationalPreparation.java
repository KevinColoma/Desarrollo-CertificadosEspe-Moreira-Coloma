/**
 * Archivo: Sigi4cOperationalPreparation.java. Modulo: certificados.
 * Prepara los cuatro servicios Oracle como una unidad privada, sin HTTP ni registro automatico.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.config.AuthModeGuard;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Sin main, SpringApplication, conector, controllers o @Bean.
 * La aprobacion administrativa y el futuro host HTTP siguen fuera de este incremento.
 */
public final class Sigi4cOperationalPreparation {

    private Sigi4cOperationalPreparation() {}

    public static ReadyServices prepare(Environment environment, MockIdentityCatalog catalog, OwnResourceAccess access,
                                        ParticipationRowMapper portfolioMapper, InternalRequestMapper requestMapper) {
        return prepare(environment, catalog, access, portfolioMapper, requestMapper,
                checked -> new Sigi4cDataSourceConfiguration().sigi4cPools(checked),
                pools -> new Sigi4cOperationalAccreditation().verify(pools));
    }

    public static ReadyServices prepare(Environment environment, MockIdentityCatalog catalog, OwnResourceAccess access,
                                        ParticipationRowMapper portfolioMapper, InternalRequestMapper requestMapper,
                                        Sigi4cJdbcTimeouts timeouts) {
        Objects.requireNonNull(timeouts, "timeouts");
        return prepare(environment, catalog, access, portfolioMapper, requestMapper,
                checked -> new Sigi4cDataSourceConfiguration().sigi4cPools(checked, timeouts),
                pools -> new Sigi4cOperationalAccreditation().verify(pools));
    }

    // Costuras exclusivas del paquete para inyectar JDBC simulado, nunca seleccionadas por propiedades.
    static ReadyServices prepare(Environment environment, MockIdentityCatalog catalog, OwnResourceAccess access,
                                 ParticipationRowMapper portfolioMapper, InternalRequestMapper requestMapper,
                                 Function<Environment, Sigi4cDataSourceConfiguration.Pools> poolFactory,
                                 Consumer<Sigi4cDataSourceConfiguration.Pools> accreditation) {
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(portfolioMapper, "portfolioMapper");
        Objects.requireNonNull(requestMapper, "requestMapper");
        Sigi4cOperationalAccreditation.requireIndependentBoundary();
        var checked = settings(Objects.requireNonNull(environment, "environment"));
        // Se adquieren pools solo tras validar el snapshot; nunca se reutilizan los del host habitual.
        var pools = Objects.requireNonNull(poolFactory.apply(checked));
        Sigi4cPortfolioReadAssembly portfolio = null;
        try {
            accreditation.accept(pools);
            var identities = new Sigi4cIdentityReadAssembly(pools);
            portfolio = new Sigi4cPortfolioReadAssembly(pools, access, portfolioMapper);
            var tracking = new Sigi4cReadAssembly(pools, access, requestMapper);
            var registration = new Sigi4cRegistrationAssembly(pools, access, requestMapper);
            // No se publica ninguna referencia hasta que todos los ensamblajes terminaron.
            return new ReadyServices(pools, portfolio, new MockIdentityService(catalog, identities.reader()),
                    tracking.service(), registration.service());
        } catch (RuntimeException | Error failure) {
            if (portfolio != null) {
                closeAfterFailure(portfolio, failure);
            }
            closeAfterFailure(pools, failure);
            // No devolver mensajes JDBC, URLs, filas ni credenciales desde esta frontera.
            throw new IllegalStateException("SIGI4C operational preparation failed; no services were published.");
        }
    }

    static ConfigurableEnvironment settings(Environment input) {
        for (String key : List.of("sigi4c.operational.enabled", "sigi4c.operational.read-checks-authorized")) {
            require("true".equals(input.getProperty(key)), "Explicit operational read authorization is required.");
        }
        require("none".equals(input.getProperty("spring.main.web-application-type")),
                "Operational preparation is non-web only.");
        require(!input.getProperty("sigi4c.enabled", Boolean.class, false)
                        && !input.getProperty("sigi4c.demo.enabled", Boolean.class, false)
                        && !input.getProperty("sigi4c.test.http-sandbox.enabled", Boolean.class, false),
                "Global or synthetic 4C activation cannot be combined with operational preparation.");
        // No admitir la configuracion habitual ni un contenedor JPA ajeno como origen parcial.
        for (String key : List.of("spring.datasource.url", "spring.datasource.jndi-name",
                "spring.jpa.properties.hibernate.default_schema", "spring.config.import", "spring.profiles.include")) {
            require(!input.containsProperty(key), "Historical or external persistence configuration is not accepted.");
        }
        var values = new LinkedHashMap<String, Object>();
        for (String key : List.of("sigi4c.operational.authorization-reference", "sigi4c.jdbc-url",
                "sigi4c.authorized-destination.host", "sigi4c.authorized-destination.port",
                "sigi4c.authorized-destination.service",
                "app.auth.mode", "app.environment", "server.address", "server.forward-headers-strategy")) {
            String value = input.getProperty(key);
            require(value != null && !value.isBlank(), "Incomplete operational preparation settings.");
            values.put(key, value);
        }
        require(!input.containsProperty("management.server.port"), "A management listener is not accepted.");
        require(List.of(input.getActiveProfiles()).equals(List.of("mock")),
                "Only the isolated local Mock contract is supported; WSO2 person mapping is not approved.");
        Sigi4cDestinationPolicy.authorize((String) values.get("sigi4c.jdbc-url"),
                (String) values.get("sigi4c.authorized-destination.host"),
                (String) values.get("sigi4c.authorized-destination.port"),
                (String) values.get("sigi4c.authorized-destination.service"));
        var checked = new StandardEnvironment();
        checked.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        checked.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        checked.getPropertySources().addFirst(new MapPropertySource("reviewed-operational-snapshot", values));
        checked.setActiveProfiles("mock");
        // Reutilizar la guarda sin copiarla ni abrir un ApplicationContext web.
        try (var guard = new AnnotationConfigApplicationContext()) {
            guard.setEnvironment(checked);
            guard.register(AuthModeGuard.class);
            guard.refresh();
        }
        // Autorizar destino y modo antes de acceder a las credenciales.
        for (String key : List.of("sigi4c.ro.password", "sigi4c.reg.password")) {
            String value = input.getProperty(key);
            require(value != null && !value.isBlank(), "Incomplete operational preparation settings.");
            values.put(key, value);
        }
        return checked;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static void closeAfterFailure(AutoCloseable resource, Throwable original) {
        try {
            resource.close();
        } catch (Exception | Error closeFailure) {
            original.addSuppressed(closeFailure);
        }
    }

    /** Unidad lista solo para un futuro host separado; no es permiso para publicar HTTP. */
    public static final class ReadyServices implements AutoCloseable {
        private final Sigi4cDataSourceConfiguration.Pools pools;
        private final Sigi4cPortfolioReadAssembly portfolio;
        private final MockIdentityService identities;
        private final InternalRequestQueryService tracking;
        private final InternalRequestCommandService registration;
        private boolean closed;

        private ReadyServices(Sigi4cDataSourceConfiguration.Pools pools, Sigi4cPortfolioReadAssembly portfolio,
                              MockIdentityService identities, InternalRequestQueryService tracking,
                              InternalRequestCommandService registration) {
            this.pools = pools;
            this.portfolio = portfolio;
            this.identities = identities;
            this.tracking = tracking;
            this.registration = registration;
        }

        public synchronized MockIdentityService identities() { requireOpen(); return identities; }
        public synchronized ParticipationQueryService portfolio() { requireOpen(); return portfolio.service(); }
        public synchronized InternalRequestQueryService tracking() { requireOpen(); return tracking; }
        public synchronized InternalRequestCommandService registration() { requireOpen(); return registration; }

        private void requireOpen() {
            require(!closed, "SIGI4C operational services are closed.");
        }

        @Override
        public synchronized void close() {
            if (!closed) {
                closed = true;
                try {
                    portfolio.close();
                } finally {
                    pools.close();
                }
            }
        }
    }
}
