/**
 * Archivo: CertificateTechnicalPdfHttpTest.java. Modulo: certificados.
 * HTTP real contra el host H2 existente en modo PDF sintetico de lectura.
 * Comprueba permisos, titularidad, entrega y cierre; no registra ni conecta Oracle.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.config.GlobalExceptionHandler;
import ec.edu.espe.sigi.certificates.config.AuthModeGuard;
import ec.edu.espe.sigi.certificates.core.controller.certificates.CertificateTechnicalPdfController;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateTechnicalPdfService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.List;

import static ec.edu.espe.sigi.certificates.security.MockSessionController.*;
import static ec.edu.espe.sigi.certificates.utils.ApiConstants.OWN_CERTIFICATE_REQUESTS;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class CertificateTechnicalPdfHttpTest {
    private static final String PDF = OWN_CERTIFICATE_REQUESTS + "/9101/technical-preview.pdf";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static ConfigurableApplicationContext context;
    private static URI base;

    @BeforeAll static void start() {
        context = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE}, new MockEnvironment(), 0);
        base = URI.create("http://127.0.0.1:" + ((ServletWebServerApplicationContext) context).getWebServer().getPort());
    }

    @AfterAll static void close() throws Exception {
        if (context != null) {
            var store = context.getBean(Sigi4cHttpStore.class);
            assertThat(new JdbcTemplate(store.read).queryForObject(
                    "SELECT COUNT(*) FROM SIGI4C_OWNER.V_RO_SOLICITUD_INTERNA", Long.class)).isEqualTo(3);
            var factory = context.getBean(Sigi4cPortfolioReadAssembly.class).factory();
            context.close();
            assertThat(factory.isOpen()).isFalse();
            assertThatThrownBy(store.read::getConnection).isInstanceOf(java.sql.SQLException.class);
        }
    }

    @Test void deliversOnlyATechnicalPdfWithSafeNameAndSensitiveHeaders() throws Exception {
        var actor = login("docente-carlos");
        var response = actor.get(PDF);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/pdf");
        assertThat(response.headers().firstValue("Content-Disposition"))
                .hasValue("attachment; filename=\"vista-previa-tecnica-solicitud-9101.pdf\"");
        assertThat(response.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store", "private");
        assertThat(response.headers().firstValue("Pragma")).hasValue("no-cache");
        assertThat(response.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(response.headers().firstValue("Content-Length")).hasValue("" + response.body().length);
        try (var pdf = Loader.loadPDF(response.body())) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("SYNTHETIC-6A-CERT", "SIN VALIDEZ INSTITUCIONAL");
        }
        var permissions = JSON.readTree(actor.get("/api/v1.0/private/me").body()).path("permissions").toString();
        assertThat(permissions).contains("VIEW_OWN_INTERNAL_REQUESTS").doesNotContain("CREATE_OWN_INTERNAL_REQUEST");
        assertThat(context.getBeansOfType(InternalRequestCommandService.class)).isEmpty();
    }

    @Test void rejectsAnonymousOtherOwnerAndMissingPermission() throws Exception {
        assertThat(new Actor().get(PDF).statusCode()).isEqualTo(401);
        assertThat(login("docente-lucia").get(PDF).statusCode()).isEqualTo(404);
        var denied = login("analista-paula").get(PDF);
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(denied.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
    }

    @Test void rejectsRegisteredExternalAndMissingResourcesWithoutRevealingOwnership() throws Exception {
        var actor = login("docente-carlos");
        assertThat(actor.get(OWN_CERTIFICATE_REQUESTS + "/9102/technical-preview.pdf").statusCode()).isEqualTo(400);
        for (long id : List.of(9103L, 9201L, 9999L)) {
            var response = actor.get(OWN_CERTIFICATE_REQUESTS + "/" + id + "/technical-preview.pdf");
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(response.headers().firstValue("Content-Type").orElse("")).doesNotContain("application/pdf");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "10000000000", "abc", "1.5"})
    void rejectsInvalidIds(String id) throws Exception {
        assertThat(login("docente-carlos").get(OWN_CERTIFICATE_REQUESTS + "/" + id + "/technical-preview.pdf")
                .statusCode()).isEqualTo(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"filename=secret.pdf", "personId=7202", "signature=active", "template=official",
            "issuedOnly=true", "filename=a&filename=b"})
    void rejectsAllClientContentAndFilenameParameters(String parameters) throws Exception {
        assertThat(login("docente-carlos").get(PDF + "?" + parameters).statusCode()).isEqualTo(400);
    }

    @Test void keepsTheRouteAbsentWithoutTheSyntheticPdfProfile() {
        try (var normal = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.ENABLE}, new MockEnvironment(), 0)) {
            var paths = normal.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)
                    .getHandlerMethods().keySet().stream().flatMap(m -> m.getPatternValues().stream()).toList();
            assertThat(paths).noneMatch(path -> path.endsWith("technical-preview.pdf"));
            assertThat(normal.getBeansOfType(CertificateTechnicalPdfService.class)).isEmpty();
        }
    }

    @Test void convertsGenerationFailureToANeutralNonCached503() throws Exception {
        var service = mock(CertificateTechnicalPdfService.class);
        when(service.generate(9101)).thenThrow(new PdfGenerationException());
        standaloneSetup(new CertificateTechnicalPdfController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build()
                .perform(get(PDF)).andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Cache-Control", "no-store, private, max-age=0"))
                .andExpect(content().string(""));
    }

    @Test void rejectsTheExtraProfileUnlessTheExplicitIsolatedDemoFlagsArePresent() {
        new ApplicationContextRunner().withUserConfiguration(AuthModeGuard.class)
                .withPropertyValues("spring.profiles.active=mock,synthetic-pdf", "app.auth.mode=mock",
                        "app.environment=local", "server.address=127.0.0.1", "server.forward-headers-strategy=none")
                .run(candidate -> assertThat(candidate).hasFailed());
    }

    private static Actor login(String alias) throws Exception {
        var actor = new Actor();
        var csrf = JSON.readTree(actor.get(CSRF_PATH).body()).path("token").asText();
        var request = HttpRequest.newBuilder(base.resolve(SESSION_PATH)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString("{\"alias\":\"" + alias + "\"}")).build();
        assertThat(actor.client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(204);
        return actor;
    }
    private static class Actor {
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
        HttpResponse<byte[]> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(20)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
