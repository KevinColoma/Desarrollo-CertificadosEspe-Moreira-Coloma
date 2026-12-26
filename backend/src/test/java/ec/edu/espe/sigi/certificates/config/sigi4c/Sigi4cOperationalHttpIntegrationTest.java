/**
 * Archivo: Sigi4cOperationalHttpIntegrationTest.java. Modulo: certificados.
 * Contexto HTTP productivo sobre servicios H2, con acreditacion simulada explicitamente.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.config.IdentityPersistenceConfig;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.config.Wso2SecurityConfig;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestCommandController;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRepository;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import javax.sql.DataSource;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static ec.edu.espe.sigi.certificates.security.MockSessionController.CSRF_PATH;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.SESSION_PATH;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cOperationalHttpIntegrationTest {
    private static final String ME = "/api/v1.0/private/me";
    private static final String PORTFOLIO = ApiConstants.OWN_PARTICIPATIONS;
    private static final String REQUESTS = ApiConstants.OWN_CERTIFICATE_REQUESTS;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final MockIdentityCatalog CATALOG = new MockIdentityCatalog(
            Map.of("one", 7101L, "two", 7202L, "analyst", 7303L));

    @Test
    void realHttpUsesAllPreparedServicesAndNeverAcceptsBusinessDuringRefresh() throws Exception {
        var fixture = new Fixture();
        try (var host = fixture.start(true)) {
            assertThat(fixture.events).startsWith("simulated-accreditation", "context", "refresh-gate-503");
            var context = fixture.context;
            var connectors = ((org.springframework.boot.web.embedded.tomcat.TomcatWebServer)
                    context.getWebServer()).getTomcat().getService().findConnectors();
            assertThat(connectors).hasSize(1);
            assertThat(connectors[0].getProperty("address").toString()).contains("127.0.0.1");
            for (Class<?> type : List.of(DataSource.class, EntityManagerFactory.class, PlatformTransactionManager.class,
                    PersonRepository.class, ParticipationQueryRepository.class, IdentityQueryService.class,
                    IdentityPersistenceConfig.class, Wso2SecurityConfig.class, Sigi4cDataSourceConfiguration.Pools.class)) {
                assertThat(context.getBeansOfType(type)).as(type.getSimpleName()).isEmpty();
            }
            var paths = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)
                    .getHandlerMethods().keySet().stream().flatMap(mapping -> mapping.getPatternValues().stream())
                    .distinct().toList();
            assertThat(paths).containsExactlyInAnyOrder(CSRF_PATH, SESSION_PATH, ME, PORTFOLIO,
                    PORTFOLIO + "/{participationId}", REQUESTS, REQUESTS + "/{requestId}");
            assertThat(fixture.portfolio.factory().getMetamodel().getEntities()).isEmpty();
            var one = new Actor(host.port());
            assertThat(one.get(ME).statusCode()).isEqualTo(401);
            assertThat(one.get(CSRF_PATH).headers().firstValue("Set-Cookie").orElse(""))
                    .contains("SIGI4C_ORACLE_LAB_SESSION", "HttpOnly", "SameSite=Strict");
            one.login("one");
            assertThat(JSON.readTree(one.get(ME).body()).path("displayName").asText()).isEqualTo("Carlos Alberto Andrade Vega");
            assertThat(JSON.readTree(one.get(PORTFOLIO).body()).path("totalElements").asLong()).isEqualTo(10);
            var created = one.register(8104);
            assertThat(created.statusCode()).isEqualTo(201);
            long id = JSON.readTree(created.body()).path("requestId").asLong();
            assertThat(JSON.readTree(one.get(REQUESTS + "/" + id).body())).isEqualTo(JSON.readTree(created.body()));
            assertThat(one.register(8104).statusCode()).isEqualTo(200);
            assertThat(fixture.store.countPair(7101, 8104)).isEqualTo(1);
            var two = new Actor(host.port());
            two.login("two");
            assertThat(two.get(PORTFOLIO + "/8104").statusCode()).isEqualTo(404);
            assertThat(two.get(REQUESTS + "/" + id).statusCode()).isEqualTo(404);
            assertThat(two.register(8104).statusCode()).isEqualTo(404);
            assertThat(one.send("POST", REQUESTS, "{\"participationId\":8108}", "X-XSRF-TOKEN", "invalid")
                    .statusCode()).isEqualTo(403);
            assertThat(one.send("POST", REQUESTS, "{\"participationId\":8108,\"personId\":7202}",
                    "X-XSRF-TOKEN", one.csrf()).statusCode()).isEqualTo(400);
            assertThat(one.send("GET", ME, null, "X-Mock-User", "two").statusCode()).isEqualTo(400);
            assertThat(one.send("GET", ME, null, "X-Forwarded-Host", "example.invalid").statusCode()).isEqualTo(200);
            try (var socket = new java.net.Socket("127.0.0.1", host.port())) {
                socket.setSoTimeout(5000);
                socket.getOutputStream().write(("GET " + CSRF_PATH
                        + " HTTP/1.1\r\nHost: example.invalid\r\nConnection: close\r\n\r\n")
                        .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                assertThat(new String(socket.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII))
                        .startsWith("HTTP/1.1 403");
            }
            var analyst = new Actor(host.port());
            analyst.login("analyst");
            assertThat(analyst.get(PORTFOLIO).statusCode()).isEqualTo(403);
            assertThat(analyst.register(8108).statusCode()).isEqualTo(403);
            for (String path : List.of("/actuator", "/swagger-ui.html", "/v3/api-docs", "/h2-console")) {
                assertThat(one.get(path).statusCode()).isNotEqualTo(200);
            }
            host.revoke(); // Misma parada ante una revocacion o un error operativo posterior al arranque.
            assertThatThrownBy(() -> one.get(ME)).isInstanceOf(java.io.IOException.class);
        }
        assertThat(fixture.events).endsWith("http-stopped", "factory-closed", "pools-closed");
        verify(fixture.ready).close();
    }

    @Test
    void readOnlyWindowNeverPublishesRegistrationOrGrantsTheCreatePermission() throws Exception {
        var fixture = new Fixture();
        try (var host = fixture.start(false)) {
            assertThat(fixture.context.getBeansOfType(InternalRequestCommandController.class)).isEmpty();
            assertThat(fixture.context.getBeansOfType(InternalRequestCommandService.class)).isEmpty();
            var actor = new Actor(host.port());
            actor.login("one");
            assertThat(JSON.readTree(actor.get(ME).body()).path("permissions").toString())
                    .doesNotContain("CREATE_OWN_INTERNAL_REQUEST");
            assertThat(actor.register(8104).statusCode()).isEqualTo(403);
            assertThat(fixture.store.countPair(7101, 8104)).isZero();
            assertThat(actor.get(REQUESTS).statusCode()).isEqualTo(200);
        }
    }

    @Test
    void genuineListenerBindFailureClosesThePreparedUnit() throws Exception {
        var fixture = new Fixture();
        try (var reservation = new java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            var env = Sigi4cOperationalHttpHostTest.settings().withProperty("server.port", "" + reservation.getLocalPort());
            assertThatThrownBy(() -> Sigi4cOperationalHttpHost.start(env, CATALOG,
                    Sigi4cOperationalHttpHostTest.approval(true), fixture.preparation(),
                    fixture.contextFactory(false), Sigi4cOperationalHttpHostTest.CLOCK, false))
                    .isInstanceOf(IllegalStateException.class);
            verify(fixture.ready).close();
            assertThat(fixture.events).endsWith("factory-closed", "pools-closed");
        }
    }

    @Test
    void genuineContextComponentFailureCannotOpenBusinessHttp() {
        var fixture = new Fixture();
        assertThatThrownBy(() -> Sigi4cOperationalHttpHost.start(Sigi4cOperationalHttpHostTest.settings(), CATALOG,
                Sigi4cOperationalHttpHostTest.approval(true), fixture.preparation(), (env, services, gate, writing) -> {
                    var context = Sigi4cOperationalWebContext.create(env, services, gate, writing);
                    context.registerBean("syntheticBrokenComponent", Object.class, () -> {
                        throw new IllegalStateException("Synthetic context failure");
                    });
                    return context;
                }, Sigi4cOperationalHttpHostTest.CLOCK, true)).isInstanceOf(IllegalStateException.class);
        verify(fixture.ready).close();
        assertThat(fixture.portfolio.factory().isOpen()).isFalse();
    }

    @Test
    void expiryAutomaticallyStopsTheListenerAndThenReleasesResources() throws Exception {
        var fixture = new Fixture();
        var now = Instant.parse("2026-12-03T12:00:00Z");
        var expires = now.plusSeconds(1);
        var clock = mock(Clock.class);
        when(clock.instant()).thenReturn(now);
        var approval = new Sigi4cOperationalHttpHost.Approval(
                Sigi4cOperationalHttpHost.TransportDecision.TCP_LAB_EXPLICITLY_APPROVED,
                "SYNTHETIC-HTTP", "SYNTHETIC-NETWORK", "SYNTHETIC-TIMEOUTS", expires, "");
        try (var host = Sigi4cOperationalHttpHost.start(Sigi4cOperationalHttpHostTest.settings(), CATALOG, approval,
                fixture.preparation(), fixture.contextFactory(true), clock, true)) {
            when(clock.instant()).thenReturn(expires);
            assertThat(fixture.closed.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> new Actor(host.port()).get(ME)).isInstanceOf(java.io.IOException.class);
        }
    }

    private static class Fixture {
        final List<String> events = new java.util.concurrent.CopyOnWriteArrayList<>();
        final CountDownLatch closed = new CountDownLatch(1);
        Sigi4cHttpStore store;
        Sigi4cPortfolioReadAssembly portfolio;
        Sigi4cOperationalPreparation.ReadyServices ready;
        AnnotationConfigServletWebServerApplicationContext context;
        int port;
        Sigi4cOperationalHttpHost.RunningHost start(boolean writing) {
            return Sigi4cOperationalHttpHost.start(Sigi4cOperationalHttpHostTest.settings(), CATALOG,
                    Sigi4cOperationalHttpHostTest.approval(writing), preparation(), contextFactory(true),
                    Sigi4cOperationalHttpHostTest.CLOCK, true);
        }
        Sigi4cOperationalHttpHost.Preparation preparation() {
            return (env, catalog, access, mapper, requests, timeouts) -> {
                events.add("simulated-accreditation"); // H2 nunca acredita Oracle.
                try {
                    store = new Sigi4cHttpStore();
                    portfolio = new Sigi4cPortfolioReadAssembly(store.read, access, mapper,
                            org.hibernate.dialect.H2Dialect.class, null);
                    ready = mock(Sigi4cOperationalPreparation.ReadyServices.class);
                    when(ready.identities()).thenReturn(new ec.edu.espe.sigi.certificates.security.MockIdentityService(
                            catalog, new Sigi4cIdentityReadAssembly(store.read).reader()));
                    when(ready.portfolio()).thenReturn(portfolio.service());
                    when(ready.tracking()).thenReturn(new Sigi4cReadAssembly(store.read, access, requests).service());
                    when(ready.registration()).thenReturn(new InternalRequestCommandService(
                            new Sigi4cSyntheticCommandRepository(store.register), access, requests,
                            new JdbcTransactionManager(store.register)));
                    doAnswer(call -> {
                        if (port > 0) {
                            assertThatThrownBy(() -> new java.net.Socket("127.0.0.1", port))
                                    .isInstanceOf(java.io.IOException.class);
                            events.add("http-stopped");
                        }
                        portfolio.close();
                        events.add("factory-closed");
                        store.close();
                        events.add("pools-closed");
                        closed.countDown();
                        return null;
                    }).when(ready).close();
                    return ready;
                } catch (java.sql.SQLException exception) {
                    throw new IllegalStateException(exception);
                }
            };
        }
        Sigi4cOperationalHttpHost.ContextFactory contextFactory(boolean probeRefresh) {
            return (env, services, gate, writing) -> {
                events.add("context");
                context = Sigi4cOperationalWebContext.create(env, services, gate, writing);
                if (probeRefresh) context.addApplicationListener(event -> {
                    if (event instanceof ContextRefreshedEvent) {
                        port = context.getWebServer().getPort();
                        try {
                            assertThat(new Actor(port).get(CSRF_PATH).statusCode()).isEqualTo(503);
                            events.add("refresh-gate-503");
                        } catch (Exception failure) { throw new IllegalStateException(failure); }
                    }
                });
                return context;
            };
        }
    }

    private static class Actor {
        final URI base;
        final HttpClient client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(2)).build();
        Actor(int port) { base = URI.create("http://127.0.0.1:" + port); }
        HttpResponse<String> get(String path) throws Exception { return send("GET", path, null, null, null); }
        String csrf() throws Exception { return JSON.readTree(get(CSRF_PATH).body()).path("token").asText(); }
        void login(String alias) throws Exception {
            assertThat(send("POST", SESSION_PATH, "{\"alias\":\"" + alias + "\"}", "X-XSRF-TOKEN", csrf()).statusCode())
                    .isEqualTo(204);
        }
        HttpResponse<String> register(long id) throws Exception {
            return send("POST", REQUESTS, "{\"participationId\":" + id + "}", "X-XSRF-TOKEN", csrf());
        }
        HttpResponse<String> send(String method, String path, String body, String key, String value) throws Exception {
            var request = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(5));
            if (key != null) request.header(key, value);
            if (body != null) request.header("Content-Type", "application/json");
            request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
