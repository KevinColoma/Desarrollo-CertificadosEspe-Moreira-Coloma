/**
 * Archivo: Sigi4cAdministrativeIdentityHttpTest.java. Modulo: certificados.
 * Sesion/CSRF reales en H2 propia; solo identidad y denegacion, sin API administrativa.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.Arrays;
import static org.assertj.core.api.Assertions.*;

class Sigi4cAdministrativeIdentityHttpTest {
    private static final String ME = "/api/v1.0/private/me";
    private static final String SESSION = "/api/v1.0/dev/mock/session";
    private static final String CSRF = "/api/v1.0/dev/mock/csrf";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static ConfigurableApplicationContext context;
    private static URI origin;
    @BeforeAll static void open() {
        context = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE}, new MockEnvironment(), 0);
        origin = URI.create("http://127.0.0.1:" + ((ServletWebServerApplicationContext) context).getWebServer().getPort());
    }
    @AfterAll static void close() { context.close(); }

    @ParameterizedTest @CsvSource({
            "director-demo,VIEW_EXTERNAL_CASES;ASSIGN_EXTERNAL_CASE;REGISTER_EXTERNAL_CASE;REGISTER_EXTERNAL_CLARIFICATION",
            "analista-uno,VIEW_ASSIGNED_EXTERNAL_CASES;START_ASSIGNED_EXTERNAL_CASE;REVIEW_ASSIGNED_EXTERNAL_REQUEST;DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE;CLOSE_ASSIGNED_EXTERNAL_CASE",
            "analista-dos,VIEW_ASSIGNED_EXTERNAL_CASES;START_ASSIGNED_EXTERNAL_CASE;REVIEW_ASSIGNED_EXTERNAL_REQUEST;DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE;CLOSE_ASSIGNED_EXTERNAL_CASE"})
    void publishesOnlyTheExplicitCapabilitiesForEachAdministrativeIdentity(String alias, String expected) throws Exception {
        var actor = login(alias);
        // Array de cadenas: no asumir que roles y capacidades son intercambiables.
        JsonNode me = JSON.readTree(actor.get(ME).body());
        var actual = new java.util.ArrayList<String>();
        me.path("permissions").forEach(item -> actual.add(item.asText()));
        var required = new java.util.ArrayList<>(Arrays.asList(expected.split(";")));
        required.add("VIEW_OWN_CONTEXT");
        assertThat(actual).containsExactlyInAnyOrderElementsOf(required);
        assertThat(actor.get("/api/v1.0/private/me/participations").statusCode()).isEqualTo(403);
        assertThat(actor.get("/api/v1.0/private/me/certificate-requests/9101/technical-preview.pdf").statusCode()).isEqualTo(403);
    }

    @ParameterizedTest @ValueSource(strings = {"director-fernando", "analista-paula", "analista-marco", "docente-carlos"})
    void originalIdentitiesDoNotInheritAdministrativePermissions(String alias) throws Exception {
        var me = JSON.readTree(login(alias).get(ME).body());
        var actual = new java.util.ArrayList<String>();
        me.path("permissions").forEach(item -> actual.add(item.asText()));
        for (var permission : Sigi4cDemoAdministrativePolicy.Permission.values()) {
            assertThat(actual).doesNotContain(permission.name());
        }
    }

    @Test void externalPersonHasNoCatalogEntryOrAuthenticatedSession() throws Exception {
        assertThat(context.getBean(MockIdentityCatalog.class).aliases().values()).doesNotContain(7701L);
        var actor = new Actor();
        assertThat(actor.send("POST", SESSION, "{\"alias\":\"exdocente-demo\"}", actor.csrf()).statusCode()).isEqualTo(401);
        assertThat(actor.get(ME).statusCode()).isEqualTo(401);
    }

    @Test void retiredReceptionAliasCannotLogInButItsHistoricalPersonIsNotDeleted() throws Exception {
        var aliases = context.getBean(MockIdentityCatalog.class).aliases();
        assertThat(aliases).doesNotContainKey("recepcion-demo");
        assertThat(aliases.values()).doesNotContain(7601L);
        assertThat(new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner)
                .queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.PERSONA WHERE id_persona=7601", Long.class)).isEqualTo(1);
        var actor = new Actor();
        assertThat(actor.send("POST", SESSION, "{\"alias\":\"recepcion-demo\"}", actor.csrf()).statusCode()).isEqualTo(401);
        assertThat(actor.get(ME).statusCode()).isEqualTo(401);
    }

    @Test void roleRevocationTakesEffectOnTheNextRequestOfTheSameSession() throws Exception {
        var actor = login("director-demo");
        var jdbc = new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner);
        try {
            jdbc.update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7602");
            var me = JSON.readTree(actor.get(ME).body());
            assertThat(me.path("roles").size()).isZero();
            assertThat(me.path("permissions").size()).isEqualTo(1);
            assertThat(me.path("permissions").get(0).asText()).isEqualTo("VIEW_OWN_CONTEXT");
        } finally { jdbc.update("INSERT INTO SIGI4C_OWNER.PERSONA_ROL VALUES (7602,5)"); }
    }

    @Test void keepsSessionCsrfAndInputValidationForAdministrativeAliases() throws Exception {
        var actor = new Actor();
        // Tomcat puede devolver 401 tras el despacho /error del rechazo CSRF anonimo.
        assertThat(actor.send("POST", SESSION, "{\"alias\":\"director-demo\"}", null).statusCode()).isIn(401, 403);
        String previous = actor.csrf();
        assertThat(actor.send("POST", SESSION, "{\"alias\":\"director-demo\"}", previous).statusCode()).isEqualTo(204);
        assertThat(actor.send("POST", SESSION, "{\"alias\":\"analista-uno\"}", previous).statusCode()).isIn(401, 403);
        assertThat(actor.send("POST", SESSION, "{\"alias\":\"director-demo\",\"permissions\":[\"ADMIN\"]}", actor.csrf()).statusCode())
                .isEqualTo(400);
        assertThat(actor.send("DELETE", SESSION, null, null).statusCode()).isIn(401, 403);
        assertThat(actor.send("DELETE", SESSION, null, actor.csrf()).statusCode()).isEqualTo(204);
        assertThat(actor.get(ME).statusCode()).isEqualTo(401);
    }

    @Test void keepsUnimplementedAdministrativeOperationsDenied() throws Exception {
        var paths = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)
                .getHandlerMethods().keySet().stream().flatMap(m -> m.getPatternValues().stream()).toList();
        assertThat(paths).noneMatch(path -> path.contains("/reassign") || path.contains("/reopen-denied"));
        var actor = login("director-demo");
        assertThat(actor.get("/api/v1.0/private/administrative-cases").statusCode()).isEqualTo(200);
        // No hay alta generica, revision o reasignacion.
        assertThat(actor.send("POST", "/api/v1.0/private/administrative-cases", "{}", actor.csrf()).statusCode()).isIn(401, 403);
        assertThat(actor.get(ME).statusCode()).isEqualTo(200);
    }

    private static Actor login(String alias) throws Exception {
        var actor = new Actor();
        assertThat(actor.send("POST", SESSION, "{\"alias\":\"" + alias + "\"}", actor.csrf()).statusCode()).isEqualTo(204);
        return actor;
    }
    private static class Actor {
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(5)).build();
        HttpResponse<byte[]> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(origin.resolve(path)).timeout(Duration.ofSeconds(20)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
        String csrf() throws Exception { return JSON.readTree(get(CSRF).body()).path("token").asText(); }
        HttpResponse<byte[]> send(String method, String path, String body, String csrf) throws Exception {
            var request = HttpRequest.newBuilder(origin.resolve(path)).timeout(Duration.ofSeconds(20));
            if (csrf != null) request.header("X-XSRF-TOKEN", csrf);
            if (body != null) request.header("Content-Type", "application/json");
            return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
