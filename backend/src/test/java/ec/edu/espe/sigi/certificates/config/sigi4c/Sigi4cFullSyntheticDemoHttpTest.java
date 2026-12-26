/**
 * Archivo: Sigi4cFullSyntheticDemoHttpTest.java. Modulo: certificados.
 * Un servidor H2 propio verifica registro/emision/PDF en el mismo modo sintetico.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateTechnicalPdfService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.*;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class Sigi4cFullSyntheticDemoHttpTest {
    private static final String BASE = "/api/v1.0/private/me/certificate-requests";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static ConfigurableApplicationContext context;
    private static URI origin;

    @BeforeAll static void start() {
        context = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE}, new MockEnvironment(), 0);
        origin = URI.create("http://127.0.0.1:" + ((ServletWebServerApplicationContext) context).getWebServer().getPort());
    }
    @AfterAll static void close() {
        var store = context.getBean(Sigi4cHttpStore.class);
        context.close();
        assertThatThrownBy(store.read::getConnection).isInstanceOf(java.sql.SQLException.class);
    }

    @Test void registersIssuesTracksReplaysAndDownloadsTheSameSyntheticCertificate() throws Exception {
        var actor = login("docente-carlos");
        var response = actor.post("{\"participationId\":8104}");
        assertThat(response.statusCode()).isEqualTo(201);
        var request = JSON.readTree(response.body());
        assertThat(request.path("status").asText()).isEqualTo("EMITIDA");
        long id = request.path("requestId").asLong();
        assertThat(id).isGreaterThanOrEqualTo(10000);
        assertThat(request.path("certificate").path("identifier").asText()).isEqualTo("SYNTHETIC-LAB-" + id);
        var repeated = actor.post("{\"participationId\":8104}");
        assertThat(repeated.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(repeated.body())).isEqualTo(request);
        assertThat(JSON.readTree(actor.get(BASE + "/" + id).body())).isEqualTo(request);
        assertThat(JSON.readTree(login("docente-carlos").get(BASE + "/" + id).body())).isEqualTo(request);
        assertThat(login("docente-lucia").get(BASE + "/" + id + "/technical-preview.pdf").statusCode()).isEqualTo(404);
        var page = JSON.readTree(actor.get(BASE + "?issuedOnly=true&participationId=8104").body());
        assertThat(page.path("totalElements").asInt()).isEqualTo(1);
        var pdfResponse = actor.get(BASE + "/" + id + "/technical-preview.pdf");
        assertThat(pdfResponse.statusCode()).isEqualTo(200);
        assertThat(pdfResponse.headers().firstValue("content-type")).hasValue("application/pdf");
        assertThat(pdfResponse.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        try (var pdf = Loader.loadPDF(pdfResponse.body())) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            assertThat(new PDFTextStripper().getText(pdf)).contains("SIN VALIDEZ INSTITUCIONAL",
                    "VISTA PREVIA", "Carlos Alberto Andrade Vega", "el libro", "Libro integral sin proyecto", "Autora",
                    "SYNTHETIC-LAB-" + id, "No registrado");
            assertThat(pdf.getSignatureDictionaries()).isEmpty();
        }
        // Exportacion opcional de evidencia sintetica; nunca se ejecuta en la aplicacion.
        var evidence = System.getenv("SIGI_VISUAL_EVIDENCE");
        if (evidence != null) {
            var directory = java.nio.file.Path.of(evidence).toAbsolutePath().normalize();
            if (!directory.startsWith("/tmp/opencode")) throw new IllegalArgumentException("Invalid evidence directory.");
            java.nio.file.Files.write(directory.resolve("participacion-8104.pdf"), pdfResponse.body());
        }
    }

    @Test void negativeScenarioHasTrackingButNoIssuedEntryOrPdf() throws Exception {
        var actor = login("docente-carlos");
        var response = actor.post("{\"participationId\":8105}");
        assertThat(response.statusCode()).isEqualTo(201);
        var body = JSON.readTree(response.body());
        assertThat(body.path("status").asText()).isEqualTo("REGISTRADA");
        assertThat(body.path("certificate").isNull()).isTrue();
        assertThat(actor.get(BASE + "/" + body.path("requestId").asLong() + "/technical-preview.pdf").statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(actor.get(BASE + "?issuedOnly=true&participationId=8105").body())
                .path("totalElements").asInt()).isZero();
    }

    @Test void deniesAnonymousMissingPermissionsForeignParticipationAndClientStateOverrides() throws Exception {
        assertThat(new Actor().get(BASE).statusCode()).isEqualTo(401);
        assertThat(login("analista-paula").post("{\"participationId\":8104}").statusCode()).isEqualTo(403);
        assertThat(login("docente-lucia").post("{\"participationId\":8104}").statusCode()).isEqualTo(404);
        assertThat(login("docente-carlos").post("{\"participationId\":8104,\"state\":\"EMITIDA\"}").statusCode()).isEqualTo(400);
    }

    @Test void theNormalH2DemoRetainsRegistrationWithoutIssuanceOrPdfAssembly() throws Exception {
        try (var normal = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.ENABLE}, new MockEnvironment(), 0)) {
            var service = normal.getBean(InternalRequestCommandService.class);
            try {
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                        new MockPrincipal("docente-carlos", 7101, "Carlos Alberto Andrade Vega", List.of("DOCENTE")), null,
                        List.of(new SimpleGrantedAuthority("CREATE_OWN_INTERNAL_REQUEST"))));
                assertThat(service.register(8104).request().status()).isEqualTo("REGISTRADA");
                assertThat(normal.getBeansOfType(CertificateTechnicalPdfService.class)).isEmpty();
            } finally { SecurityContextHolder.clearContext(); }
        }
    }

    @Test void refusesOracleOrExternalConfigurationBeforeBuildingAnyStore() {
        assertThatThrownBy(() -> Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE},
                new MockEnvironment().withProperty("spring.datasource.url", "jdbc:oracle:thin:@unusable"), 0))
                .isInstanceOf(IllegalStateException.class);
        assertThat(context.getEnvironment().getActiveProfiles()).containsExactlyInAnyOrder("mock", "synthetic-pdf");
        assertThat(context.getEnvironment().getProperty("sigi4c.enabled")).isEqualTo("false");
        assertThat(context.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("none");
        assertThat(context.getEnvironment().getProperty("spring.flyway.enabled")).isEqualTo("false");
    }

    private static Actor login(String alias) throws Exception {
        var actor = new Actor();
        var csrf = actor.csrf();
        var request = HttpRequest.newBuilder(origin.resolve("/api/v1.0/dev/mock/session"))
                .header("Content-Type", "application/json").header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString("{\"alias\":\"" + alias + "\"}")).build();
        assertThat(actor.client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(204);
        return actor;
    }
    private static class Actor {
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(5)).build();
        HttpResponse<byte[]> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(origin.resolve(path)).timeout(Duration.ofSeconds(20)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
        String csrf() throws Exception {
            return JSON.readTree(get("/api/v1.0/dev/mock/csrf").body()).path("token").asText();
        }
        HttpResponse<byte[]> post(String body) throws Exception {
            return client.send(HttpRequest.newBuilder(origin.resolve(BASE)).timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json").header("X-XSRF-TOKEN", csrf())
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
