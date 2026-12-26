/**
 * Archivo: Sigi4cDemoHostTest.java. Modulo: certificados.
 * Prueba el launcher y el recorrido HTTP real sobre Tomcat en loopback, sin Oracle.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.pool.HikariPool;
import ec.edu.espe.sigi.certificates.config.IdentityPersistenceConfig;
import ec.edu.espe.sigi.certificates.config.Wso2SecurityConfig;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRepository;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.persistence.EntityManagerFactory;
import org.apache.catalina.connector.Connector;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.embedded.tomcat.TomcatWebServer;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import javax.sql.DataSource;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import static ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cDemoHost.ENABLE;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.CSRF_PATH;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.SESSION_PATH;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cDemoHostTest {

    private static final String ME = "/api/v1.0/private/me";
    private static final String PORTFOLIO = ApiConstants.OWN_PARTICIPATIONS;
    private static final String REQUESTS = ApiConstants.OWN_CERTIFICATE_REQUESTS;
    private static ConfigurableApplicationContext context;
    private static URI base;
    private static final ObjectMapper JSON = new ObjectMapper();

    @BeforeAll
    static void startServer() {
        try (var pools = mockConstruction(HikariPool.class)) {
            context = Sigi4cDemoHost.start(new String[]{ENABLE}, new MockEnvironment(), 0);
            int port = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            base = URI.create("http://127.0.0.1:" + port);
            assertThat(pools.constructed()).isEmpty();
        }
    }

    @AfterAll
    static void stopServerAndReleaseDatabase() {
        if (context != null) {
            var factory = context.getBean(Sigi4cPortfolioReadAssembly.class).factory();
            var ro = context.getBean(Sigi4cHttpStore.class).read;
            context.close();
            assertThat(factory.isOpen()).isFalse();
            assertThatThrownBy(ro::getConnection).isInstanceOf(java.sql.SQLException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "--sigi4c.demo.enabled=false", "--server.address=0.0.0.0",
            "--spring.profiles.active=wso2", "--sigi4c.enabled=true", "--server.port=8080"})
    void requiresExactlyTheExplicitFlagAndRejectsAdditionalArgumentsBeforePersistence(String argument) {
        String[] args = argument.isEmpty() ? new String[0] : new String[]{argument};
        try (var stores = mockConstruction(Sigi4cHttpStore.class)) {
            assertThatThrownBy(() -> Sigi4cDemoHost.start(args, new MockEnvironment(), 0))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(stores.constructed()).isEmpty();
        }
        if (!argument.isEmpty() && !argument.startsWith("--sigi4c.demo.enabled")) {
            assertThatThrownBy(() -> Sigi4cDemoHost.start(new String[]{ENABLE, argument}, new MockEnvironment(), 0))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"spring.profiles.active=wso2", "spring.profiles.active=mock,wso2",
            "spring.profiles.include=wso2", "app.auth.mode=wso2", "app.environment=production",
            "app.env=production",
            "server.address=0.0.0.0", "server.address=192.0.2.1", "sigi4c.enabled=true",
            "spring.datasource.url=jdbc:oracle:thin:@//example.invalid:1521/test",
            "sigi4c.jdbc-url=jdbc:oracle:thin:@//example.invalid:1521/sigi4c",
            "spring.config.import=optional:file:forbidden.properties",
            "spring.config.location=file:forbidden.properties", "spring.application.json={}",
            "management.server.port=9090", "server.forward-headers-strategy=framework"})
    void rejectsConflictingAmbientConfigurationBeforePersistence(String setting) {
        var keyValue = setting.split("=", 2);
        var ambient = new MockEnvironment().withProperty(keyValue[0], keyValue[1]);
        try (var stores = mockConstruction(Sigi4cHttpStore.class); var pools = mockConstruction(HikariPool.class)) {
            assertThatThrownBy(() -> Sigi4cDemoHost.start(new String[]{ENABLE}, ambient, 0))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(stores.constructed()).isEmpty();
            assertThat(pools.constructed()).isEmpty();
        }
    }

    @Test
    void configurationCannotBeImportedWithoutOptIn() {
        new WebApplicationContextRunner().withUserConfiguration(Sigi4cDemoHost.Configuration.class)
                .withPropertyValues("spring.profiles.active=mock", "app.auth.mode=mock", "app.environment=local",
                        "server.address=127.0.0.1", "server.forward-headers-strategy=none", "sigi4c.enabled=false")
                .run(candidate -> assertThat(candidate).hasFailed());
    }

    @Test
    void listensOnlyOnIpv4LoopbackAndHasNoHistoricalOrOracleInfrastructure() {
        var server = (TomcatWebServer) ((ServletWebServerApplicationContext) context).getWebServer();
        Connector[] connectors = server.getTomcat().getService().findConnectors();
        assertThat(connectors).hasSize(1);
        assertThat(connectors[0].getProperty("address").toString()).contains("127.0.0.1");
        assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("mock");
        assertThat(context.getEnvironment().getProperty("sigi4c.enabled")).isEqualTo("false");
        for (Class<?> type : List.of(Sigi4cDataSourceConfiguration.Pools.class, DataSource.class,
                EntityManagerFactory.class, PlatformTransactionManager.class, IdentityPersistenceConfig.class,
                Wso2SecurityConfig.class, PersonRepository.class, ParticipationQueryRepository.class, IdentityQueryService.class)) {
            assertThat(context.getBeansOfType(type)).as(type.getSimpleName()).isEmpty();
        }
        assertThat(context.getBean(Sigi4cPortfolioReadAssembly.class).factory().getMetamodel().getEntities()).isEmpty();
        var store = context.getBean(Sigi4cHttpStore.class);
        assertThat(store.read).isNotSameAs(store.register);
        assertThat(new JdbcTemplate(store.owner).queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'TESIS_ESPE'", Long.class)).isZero();
        var paths = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class).getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream()).distinct().toList();
        assertThat(paths).containsExactlyInAnyOrder(CSRF_PATH, SESSION_PATH, ME, PORTFOLIO,
                PORTFOLIO + "/{participationId}", REQUESTS, REQUESTS + "/{requestId}", "/error");
    }

    @Test
    void realHttpJourneyCreatesTracksReplaysAndIsolatesTwoPeople() throws Exception {
        var one = login("docente-carlos");
        var me = one.get(ME);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(json(me).path("displayName").asText()).isEqualTo("Carlos Alberto Andrade Vega");
        var page = one.get(PORTFOLIO + "?category=LIBRO");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(json(page).path("items").findValuesAsText("participationId")).contains("8104");
        assertThat(one.get(PORTFOLIO + "/8104").statusCode()).isEqualTo(200);
        var created = one.register(8104);
        assertThat(created.statusCode()).isEqualTo(201);
        long requestId = json(created).path("requestId").asLong();
        assertThat(created.headers().firstValue("Location")).hasValue(REQUESTS + "/" + requestId);
        assertThat(json(one.get(REQUESTS + "/" + requestId))).isEqualTo(json(created));
        assertThat(json(one.get(REQUESTS + "?participationId=8104")).path("totalElements").asLong()).isEqualTo(1);
        var repeated = one.register(8104);
        assertThat(repeated.statusCode()).isEqualTo(200);
        assertThat(json(repeated)).isEqualTo(json(created));
        var two = login("docente-lucia");
        assertThat(json(two.get(PORTFOLIO)).path("totalElements").asLong()).isEqualTo(2);
        assertThat(two.get(PORTFOLIO + "/8104").statusCode()).isEqualTo(404);
        assertThat(two.get(REQUESTS + "/" + requestId).statusCode()).isEqualTo(404);
        assertThat(two.register(8104).statusCode()).isEqualTo(404);
        assertThat(two.register(8202).statusCode()).isEqualTo(201);
        assertThat(context.getBean(Sigi4cHttpStore.class).countPair(7101, 8104)).isEqualTo(1);
    }

    @Test
    void realHttpEnforcesAnonymousPermissionsCsrfAndNoAdministrativeRoutes() throws Exception {
        assertThat(new Actor().get(ME).statusCode()).isEqualTo(401);
        var analyst = login("analista-paula");
        assertThat(analyst.get(PORTFOLIO).statusCode()).isEqualTo(403);
        assertThat(analyst.get(REQUESTS).statusCode()).isEqualTo(403);
        assertThat(analyst.register(8108).statusCode()).isEqualTo(403);
        var teacher = login("docente-carlos");
        assertThat(teacher.send("POST", REQUESTS, "{\"participationId\":8108}", "X-XSRF-TOKEN", "invalid")
                .statusCode()).isEqualTo(403);
        for (String path : List.of("/actuator", "/actuator/env", "/v3/api-docs", "/swagger-ui.html", "/h2-console")) {
            assertThat(teacher.get(path).statusCode()).isNotEqualTo(200);
        }
        assertThat(context.getBean(Sigi4cHttpStore.class).countPair(7101, 8108)).isZero();
    }

    @Test
    void realHttpRejectsAnExternalHostEvenFromALoopbackSocket() throws Exception {
        try (var socket = new java.net.Socket("127.0.0.1", base.getPort())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(("GET " + CSRF_PATH
                    + " HTTP/1.1\r\nHost: example.invalid\r\nConnection: close\r\n\r\n")
                    .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            var response = new String(socket.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII);
            assertThat(response).startsWith("HTTP/1.1 403");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"analista-marco", "director-fernando"})
    void remainingSyntheticAliasesNeverGainBusinessPermissionsFromTheirLabels(String alias) throws Exception {
        var actor = login(alias);
        assertThat(json(actor.get(ME)).path("permissions").toString()).isEqualTo("[\"VIEW_OWN_CONTEXT\"]");
        assertThat(actor.get(PORTFOLIO).statusCode()).isEqualTo(403);
        assertThat(actor.register(8108).statusCode()).isEqualTo(403);
    }

    @Test
    void realHttpKeepsAliasesServerControlledAndRejectsIdentitySpoofing() throws Exception {
        var actor = new Actor();
        assertThat(actor.send("POST", SESSION_PATH, "{\"alias\":\"7101\"}", "X-XSRF-TOKEN", actor.csrf()).statusCode()).isEqualTo(400);
        assertThat(actor.send("POST", SESSION_PATH, "{\"alias\":\"unknown\"}", "X-XSRF-TOKEN", actor.csrf()).statusCode()).isEqualTo(401);
        assertThat(actor.send("POST", SESSION_PATH, "{\"alias\":\"docente-carlos\",\"personId\":7202}",
                "X-XSRF-TOKEN", actor.csrf()).statusCode()).isEqualTo(400);
        actor = login("docente-carlos");
        assertThat(actor.send("GET", ME, null, "X-Mock-User", "docente-lucia").statusCode()).isEqualTo(400);
        assertThat(actor.send("GET", ME, null, "X-Mock-Role", "ADMIN").statusCode()).isEqualTo(400);
        assertThat(actor.send("POST", REQUESTS, "{\"participationId\":8108,\"personId\":7202}",
                "X-XSRF-TOKEN", actor.csrf()).statusCode()).isEqualTo(400);
        assertThat(actor.send("POST", REQUESTS + "?personId=7202", "{\"participationId\":8108}",
                "X-XSRF-TOKEN", actor.csrf()).statusCode()).isEqualTo(400);
        assertThat(actor.get(PORTFOLIO + "?personId=7202").statusCode()).isEqualTo(400);
        assertThat(actor.send("GET", ME, null, "X-Forwarded-For", "192.0.2.1").statusCode()).isEqualTo(200);
        assertThat(json(actor.send("GET", ME, null, "X-Person-Id", "7202")).path("displayName").asText())
                .isEqualTo("Carlos Alberto Andrade Vega");
        assertThat(json(actor.get(ME)).path("displayName").asText()).isEqualTo("Carlos Alberto Andrade Vega");
    }

    private static Actor login(String alias) throws Exception {
        var actor = new Actor();
        assertThat(actor.send("POST", SESSION_PATH, "{\"alias\":\"" + alias + "\"}",
                "X-XSRF-TOKEN", actor.csrf()).statusCode()).isEqualTo(204);
        return actor;
    }

    private static JsonNode json(HttpResponse<String> response) throws Exception {
        return JSON.readTree(response.body());
    }

    private static class Actor {
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();

        HttpResponse<String> get(String path) throws Exception { return send("GET", path, null, null, null); }
        String csrf() throws Exception {
            var response = get(CSRF_PATH);
            assertThat(response.statusCode()).isEqualTo(200);
            return json(response).path("token").asText();
        }
        HttpResponse<String> register(long id) throws Exception {
            return send("POST", REQUESTS, "{\"participationId\":" + id + "}", "X-XSRF-TOKEN", csrf());
        }
        HttpResponse<String> send(String method, String path, String body, String header, String value) throws Exception {
            var request = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(10));
            if (header != null) request.header(header, value);
            if (body != null) request.header("Content-Type", "application/json");
            request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
