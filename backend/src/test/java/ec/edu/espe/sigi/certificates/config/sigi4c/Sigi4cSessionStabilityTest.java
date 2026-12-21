/**
 * Archivo: Sigi4cSessionStabilityTest.java. Modulo certificados.
 * Reproduce HTTP/sesion/CSRF reales del host con identidad en memoria y servicios dobles.
 * Sin DataSource, JPA, H2 u Oracle; no prueba ni ejecuta persistencia.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import javax.sql.DataSource;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static ec.edu.espe.sigi.certificates.security.MockSessionController.CSRF_PATH;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.SESSION_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class Sigi4cSessionStabilityTest {
    private static final String ME = "/api/v1.0/private/me";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void registrationPermissionDoesNotReplaceOrInvalidateSessionAndConsecutiveReadsRemainAuthenticated() throws Exception {
        try (var fixture = new Fixture(true)) {
            assertThat(fixture.send("GET", ME, null, null).statusCode()).isEqualTo(401);
            fixture.login();
            for (int i = 0; i < 8; i++) {
                var response = fixture.send("GET", ME, null, null);
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(response.headers().firstValue("Set-Cookie").isPresent())
                        .as("an authenticated read must not rotate the session cookie").isFalse();
                var me = JSON.readTree(response.body());
                assertThat(me.path("username").asText()).isEqualTo("lab-docente-a");
                assertThat(me.path("permissions").toString()).contains("CREATE_OWN_INTERNAL_REQUEST");
            }
            // Otro ciclo CSRF no sustituye la seleccion autenticada.
            var csrf = fixture.csrf();
            assertThat(fixture.send("GET", ME, null, null).statusCode()).isEqualTo(200);
            assertThat(fixture.send("DELETE", SESSION_PATH, null, csrf).statusCode()).isEqualTo(204);
            assertThat(fixture.send("GET", ME, null, null).statusCode()).isEqualTo(401);
            verifyNoInteractions(fixture.commands);
        }
    }

    @Test
    void readOnlyModeOmitsRegistrationPermissionWithoutRejectingAuthenticatedContext() throws Exception {
        try (var fixture = new Fixture(false)) {
            fixture.login();
            var response = fixture.send("GET", ME, null, null);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(response.body()).path("permissions").toString())
                    .contains("VIEW_OWN_PARTICIPATIONS").doesNotContain("CREATE_OWN_INTERNAL_REQUEST");
        }
    }

    @Test
    void actualIdentityRevocationProduces401Not403WhileCsrfRejectionDoesNotLogOut() throws Exception {
        try (var fixture = new Fixture(true)) {
            fixture.login();
            assertThat(fixture.send("DELETE", SESSION_PATH, null, "invalid-test-token").statusCode()).isEqualTo(403);
            assertThat(fixture.send("GET", ME, null, null).statusCode()).isEqualTo(200);
            fixture.available.set(false);
            assertThat(fixture.send("GET", ME, null, null).statusCode()).isEqualTo(401);
            fixture.available.set(true);
            // MockAuthFilter invalido la seleccion: restaurar identidad no revive la sesion.
            assertThat(fixture.send("GET", ME, null, null).statusCode()).isEqualTo(401);
            verifyNoInteractions(fixture.commands);
        }
    }

    @Test
    void twoRequestsPreparedWithTheSameAuthenticatedCookieDoNotInvalidateEachOther() throws Exception {
        try (var fixture = new Fixture(true)) {
            fixture.login();
            // Dos peticiones preparadas antes de recibir respuestas usan la misma cookie.
            // Sus valores nunca se imprimen, comparan en aserciones ni persisten.
            var headers = fixture.cookies.get(fixture.base.resolve(ME), Map.of());
            String cookie = String.join("; ", headers.get("Cookie"));
            var first = HttpRequest.newBuilder(fixture.base.resolve(ME)).header("Cookie", cookie).GET().build();
            var second = HttpRequest.newBuilder(fixture.base.resolve(ME)).header("Cookie", cookie).GET().build();
            var transport = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
            assertThat(transport.send(first, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
            assertThat(transport.send(second, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
            verifyNoInteractions(fixture.commands);
        }
    }

    @Test
    void loginStillReplacesPreAuthenticationSessionAndRejectsItsPreviousCsrf() throws Exception {
        try (var fixture = new Fixture(true)) {
            String previousCsrf = fixture.csrf();
            var previousHeaders = fixture.cookies.get(fixture.base.resolve(ME), Map.of());
            String previousCookie = String.join("; ", previousHeaders.get("Cookie"));
            assertThat(fixture.send("POST", SESSION_PATH, "{\"alias\":\"lab-docente-a\"}", previousCsrf).statusCode())
                    .isEqualTo(204);
            var previousRequest = HttpRequest.newBuilder(fixture.base.resolve(ME))
                    .header("Cookie", previousCookie).GET().build();
            assertThat(HttpClient.newHttpClient().send(previousRequest, HttpResponse.BodyHandlers.discarding()).statusCode())
                    .isEqualTo(401);
            assertThat(fixture.send("DELETE", SESSION_PATH, null, previousCsrf).statusCode()).isEqualTo(403);
            assertThat(fixture.send("GET", ME, null, null).statusCode()).isEqualTo(200);
            verifyNoInteractions(fixture.commands);
        }
    }

    private static final class Fixture implements AutoCloseable {
        final AtomicBoolean available = new AtomicBoolean(true);
        final InternalRequestCommandService commands = mock(InternalRequestCommandService.class);
        final AnnotationConfigServletWebServerApplicationContext context;
        final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .cookieHandler(cookies).build();
        final URI base;
        Fixture(boolean writing) {
            var env = new StandardEnvironment();
            env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            env.getPropertySources().addFirst(new MapPropertySource("session-test-only", Map.of(
                    "app.auth.mode", "mock", "app.environment", "local", "server.address", "127.0.0.1",
                    "server.port", "0", "server.forward-headers-strategy", "none",
                    "server.servlet.session.cookie.name", "SIGI4C_ORACLE_LAB_SESSION",
                    "app.auth.mock.aliases.lab-docente-a", 11L)));
            env.setActiveProfiles("mock");
            var identities = new MockIdentityService(new MockIdentityCatalog(Map.of("lab-docente-a", 11L)),
                    id -> available.get()
                            ? Optional.of(new PersonIdentityDTO(11L, "LAB4C", "DOC-A", List.of("DOCENTE")))
                            : Optional.empty());
            var services = new Sigi4cOperationalHttpHost.Services(identities,
                    mock(ParticipationQueryService.class), mock(InternalRequestQueryService.class), commands);
            var gate = new Sigi4cOperationalHttpHost.Gate(Clock.systemUTC(), Instant.now().plusSeconds(120));
            context = Sigi4cOperationalWebContext.create(env, services, gate, writing);
            context.refresh();
            gate.accepting.set(true);
            base = URI.create("http://127.0.0.1:" + context.getWebServer().getPort());
            assertThat(context.getBeansOfType(DataSource.class)).isEmpty();
        }
        HttpResponse<String> send(String method, String path, String body, String csrf) throws Exception {
            var request = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(5));
            if (csrf != null) request.header("X-XSRF-TOKEN", csrf);
            if (body != null) request.header("Content-Type", "application/json");
            request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
        String csrf() throws Exception {
            var response = send("GET", CSRF_PATH, null, null);
            assertThat(response.statusCode()).isEqualTo(200);
            JsonNode token = JSON.readTree(response.body());
            return token.path("token").asText();
        }
        void login() throws Exception {
            assertThat(send("POST", SESSION_PATH, "{\"alias\":\"lab-docente-a\"}", csrf()).statusCode()).isEqualTo(204);
            csrf(); // Mismo orden real de MockSessionClient.open().
        }
        @Override public void close() { context.close(); }
    }
}
