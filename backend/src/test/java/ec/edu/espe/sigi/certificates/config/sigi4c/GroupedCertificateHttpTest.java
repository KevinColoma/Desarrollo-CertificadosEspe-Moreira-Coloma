/**
 * Archivo: GroupedCertificateHttpTest.java. Modulo: certificados.
 * Pruebas focalizadas con HTTP real/H2 propio y PDFBox; sin Oracle ni servicios del usuario.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.core.service.certificates.*;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.*;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroupedCertificateHttpTest {
    private static final String PATH = "/api/v1.0/private/me/grouped-certificates/generate";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static ConfigurableApplicationContext context;
    private static URI origin;
    private static JdbcTemplate jdbc;

    @BeforeAll static void open() {
        context = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE}, new MockEnvironment(), 0);
        origin = URI.create("http://127.0.0.1:" + ((ServletWebServerApplicationContext) context).getWebServer().getPort());
        jdbc = new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner);
    }
    @AfterAll static void close() { if (context != null) context.close(); }

    @Test void directlyGeneratesOneClosedProjectWithoutRequestOrInventedSettlement() throws Exception {
        long requests = count("SOLICITUD_CERTIFICADO"), certificates = count("CERTIFICADO");
        var actor = login("docente-carlos");
        var result = actor.generate(List.of(8111L));
        String text = pdf(result, 1);
        assertThat(text).contains("Carlos Alberto Andrade Vega", "docente del departamento de Computación",
                "Se certifica que", "Proyecto cerrado de demostracion", "Coordinador",
                "Estado del proyecto: Cerrado.", "SYNTHETIC-GROUP-", "Página 1 de 1",
                "Patricia Mónica Cevallos Núñez", "Director de Investigación",
                "DOCUMENTO DE DEMOSTRACIÓN")
                .doesNotContain("Liquidado", "LIQUIDADO", "Solicitud", "Analista", "VISTA PREVIA");
        assertThat(count("SOLICITUD_CERTIFICADO")).isEqualTo(requests);
        assertThat(count("CERTIFICADO")).isEqualTo(certificates);
        assertThat(result.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        assertThat(result.headers().firstValue("content-disposition").orElseThrow()).contains("attachment");
    }

    @Test void includesSeveralActivitiesAndBothActualRelatedProjectsInOneDocument() throws Exception {
        var response = login("docente-carlos").generate(List.of(8104L, 8108L, 8109L));
        String text = pdf(response, 1);
        assertThat(text).contains("Total de registros: 3", "Libro integral sin proyecto", "Publicacion integral",
                "Grupo integral", "ISBN: SYNTHETIC-ISBN", "DOI: SYNTHETIC-DOI",
                "Estado del proyecto: En ejecución", "Estado del proyecto: Cerrado",
                "Proyecto integral", "Proyecto cerrado de demostracion",
                "Sin proyectos vinculados.", "Proyectos vinculados:");
    }

    @Test void generatesSinglePdfForMixedSelectionAndReusesItInAnyOrderAfterRelogin() throws Exception {
        var first = login("docente-carlos").generate(List.of(8105L, 8104L));
        String text = pdf(first, 1);
        assertThat(text).contains("Libro integral sin proyecto", "Proyecto integral", "Estado del proyecto: En ejecución.");
        var second = login("docente-carlos").generate(List.of(8104L, 8105L));
        assertThat(second.headers().firstValue("X-Certificate-Id")).isEqualTo(first.headers().firstValue("X-Certificate-Id"));
        assertThat(pdf(second, 1)).isEqualTo(text);
        assertThat(selectionCount("8104,8105")).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_GROUPED_CERTIFICATE_ITEM
                WHERE certificate_id=?
                """, Long.class, Long.parseLong(first.headers().firstValue("X-Certificate-Id").orElseThrow()))).isEqualTo(2);
    }

    @Test void includesSeveralDistinctProjectsAndTheirStoredStates() throws Exception {
        var response = login("docente-carlos").generate(List.of(8105L, 8111L));
        assertThat(pdf(response, 1)).contains("Total de registros: 2", "Proyecto integral",
                "Proyecto cerrado de demostracion", "Estado del proyecto: En ejecución.",
                "Estado del proyecto: Cerrado.");
    }

    @Test void previewsBeforeDownloadWithoutPersistingAndReturnsTheSignedPdfOnlyWhenGenerating() throws Exception {
        long before = count("DEMO_GROUPED_CERTIFICATE");
        var actor = login("docente-carlos");
        var preview = actor.send(PATH.replace("/generate", "/preview"), "POST", "{\"participationIds\":[8104]}", actor.csrf());
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(preview.headers().firstValue("X-Certificate-Document-Mode")).hasValue("preview");
        assertThat(preview.headers().firstValue("content-disposition").orElseThrow()).contains("inline");
        try (var pdf = Loader.loadPDF(preview.body())) {
            String text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("VISTA PREVIA", "Firma pendiente de adjuntar en la descarga",
                    "SIN VALIDEZ INSTITUCIONAL", "Libro integral sin proyecto");
            assertThat(text).doesNotContain("DOCUMENTO DE DEMOSTRACIÓN");
        }
        assertThat(count("DEMO_GROUPED_CERTIFICATE")).isEqualTo(before);
        var generated = actor.generate(List.of(8104L));
        assertThat(generated.statusCode()).isEqualTo(200);
        assertThat(count("DEMO_GROUPED_CERTIFICATE")).isEqualTo(before + 1);
        try (var pdf = Loader.loadPDF(generated.body())) {
            String text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("DOCUMENTO DE DEMOSTRACIÓN", "Patricia Mónica Cevallos Núñez",
                    "Director de Investigación", "Fecha de firma:").doesNotContain("VISTA PREVIA");
        }
    }

    @Test void preventsEmptyRepeatedForeignAndClientSuppliedDataWithoutPartialWrites() throws Exception {
        long before = count("DEMO_GROUPED_CERTIFICATE");
        var actor = login("docente-carlos");
        for (String body : List.of("null", "{}", "{\"participationIds\":[]}",
                "{\"participationIds\":[8104,8104]}", "{\"participationIds\":[0]}",
                "{\"participationIds\":[null]}", "{\"participationIds\":[8104.5]}",
                "{\"participationIds\":[\"8104\"]}", "{\"participationIds\":[8104],\"ownerId\":7202}",
                "{\"participationIds\":[8104],\"state\":\"EMITIDA\"}",
                "{\"participationIds\":[8104],\"html\":\"untrusted\"}")) {
            assertThat(actor.post(body).statusCode()).as(body).isEqualTo(400);
        }
        assertThat(actor.generate(List.of(8104L, 8201L)).statusCode()).isEqualTo(404);
        assertThat(actor.generate(List.of(999999L)).statusCode()).isEqualTo(404);
        assertThat(actor.generate(java.util.Collections.nCopies(51, 8104L)).statusCode()).isEqualTo(400);
        assertThat(count("DEMO_GROUPED_CERTIFICATE")).isEqualTo(before);
    }

    @Test void enforcesSessionCsrfPermissionsAndLiveRoleRevocation() throws Exception {
        assertThat(new Actor().post("{\"participationIds\":[8104]}").statusCode()).isEqualTo(401);
        var actor = login("docente-carlos");
        assertThat(actor.send(PATH, "POST", "{\"participationIds\":[8104]}", null).statusCode()).isEqualTo(403);
        for (String alias : List.of("analista-paula", "director-demo", "analista-uno", "director-fernando")) {
            assertThat(login(alias).generate(List.of(8104L)).statusCode()).isEqualTo(403);
        }
        assertThat(login("docente-lucia").generate(List.of(8104L)).statusCode()).isEqualTo(404);
        jdbc.update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7101 AND id_rol=1");
        try { assertThat(actor.generate(List.of(8104L)).statusCode()).isEqualTo(403); }
        finally { jdbc.update("INSERT INTO SIGI4C_OWNER.PERSONA_ROL VALUES (7101,1)"); }
    }

    @Test void concurrentClicksCreateOnlyOneHeaderAndOneSetOfElements() throws Exception {
        var first = login("docente-carlos"); var second = login("docente-carlos");
        String csrfA = first.csrf(), csrfB = second.csrf();
        var gate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> { gate.await(); return first.send(PATH, "POST", "{\"participationIds\":[8109,8110]}", csrfA); });
            var b = pool.submit(() -> { gate.await(); return second.send(PATH, "POST", "{\"participationIds\":[8110,8109]}", csrfB); });
            gate.countDown();
            var ra = a.get(30, TimeUnit.SECONDS); var rb = b.get(30, TimeUnit.SECONDS);
            assertThat(ra.statusCode()).isEqualTo(200); assertThat(rb.statusCode()).isEqualTo(200);
            assertThat(ra.headers().firstValue("X-Certificate-Id")).isEqualTo(rb.headers().firstValue("X-Certificate-Id"));
            assertThat(selectionCount("8109,8110")).isEqualTo(1);
            assertThat(pdf(ra, 1)).isEqualTo(pdf(rb, 1));
        } finally { pool.shutdownNow(); }
    }

    @Test void snapshotSurvivesProjectChangesAndGenerationFailureDoesNotDuplicateRecord() throws Exception {
        var renderer = new CertificatePreviewRenderer();
        var failed = mock(CertificatePdfGenerator.class);
        when(failed.generateGroupedSnapshot(anyString())).thenThrow(new ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException());
        var service = service(context.getBean(Sigi4cGroupedCertificateRepository.class), failed, renderer);
        authenticate();
        try {
            assertThatThrownBy(() -> service.generate(List.of(8105L, 8110L, 8111L)))
                    .isInstanceOf(ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException.class);
        } finally { SecurityContextHolder.clearContext(); }
        assertThat(selectionCount("8105,8110,8111")).isEqualTo(1);
        jdbc.update("UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION SET estado='EN_CIERRE' WHERE id_proyecto=8802");
        try {
            var response = login("docente-carlos").generate(List.of(8111L, 8105L, 8110L));
            assertThat(pdf(response, 1)).contains("Estado del proyecto: Cerrado").doesNotContain("Estado del proyecto: En cierre");
            assertThat(selectionCount("8105,8110,8111")).isEqualTo(1);
            assertThat(pdf(login("docente-carlos").generate(List.of(8110L, 8111L)), 1))
                    .contains("Estado del proyecto: En cierre").doesNotContain("Estado del proyecto: Cerrado");
        } finally { jdbc.update("UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION SET estado='CERRADO' WHERE id_proyecto=8802"); }
    }

    @Test void rollsBackHeaderAndAllItemsIfCompletionFails() {
        var repository = spy(context.getBean(Sigi4cGroupedCertificateRepository.class));
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("synthetic injected failure"); })
                .when(repository).complete(anyLong(), anyLong(), anyString(), anyString(), anyList());
        var renderer = new CertificatePreviewRenderer();
        authenticate();
        try {
            assertThatThrownBy(() -> service(repository,
                    new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES), renderer)
                    .generate(List.of(8101L, 8110L))).isInstanceOf(IllegalStateException.class);
        } finally { SecurityContextHolder.clearContext(); }
        assertThat(selectionCount("8101,8110")).isZero();
    }

    @Test void normalHostDoesNotAssembleGroupedGeneration() {
        try (var normal = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.ENABLE}, new MockEnvironment(), 0)) {
            assertThat(normal.getBeansOfType(GroupedCertificateService.class)).isEmpty();
        }
    }

    private static GroupedCertificateService service(Sigi4cGroupedCertificateRepository repository,
            CertificatePdfGenerator generator, CertificatePreviewRenderer renderer) {
        return new GroupedCertificateService(repository, context.getBean(ParticipationQueryService.class),
                context.getBean(PersonIdentityReader.class), context.getBean(OwnResourceAccess.class),
                new JdbcTransactionManager(context.getBean(Sigi4cHttpStore.class).owner),
                Clock.system(ZoneId.of("America/Guayaquil")), renderer, generator);
    }
    private static void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new MockPrincipal("docente-carlos", 7101, "Carlos Alberto Andrade Vega", List.of("DOCENTE")), null,
                List.of(new SimpleGrantedAuthority("VIEW_OWN_PARTICIPATIONS"),
                        new SimpleGrantedAuthority("GENERATE_OWN_GROUPED_CERTIFICATE"))));
    }
    private static long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER." + table, Long.class);
    }
    private static long selectionCount(String key) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_GROUPED_CERTIFICATE WHERE owner_id=7101 AND selection_key=?", Long.class, key);
    }
    private static String pdf(HttpResponse<byte[]> response, int pages) throws Exception {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("content-type")).hasValue("application/pdf");
        try (var pdf = Loader.loadPDF(response.body())) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(pages);
            assertThat(pdf.getSignatureDictionaries()).isEmpty();
            String text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("SIN VALIDEZ INSTITUCIONAL")
                    .doesNotContain("(EN_EJECUCION)", "(CERRADO)", "(LIQUIDADO)", "(EN_CIERRE)",
                            "(CREADO)", "(EN_PROCESO_DE_BAJA)", "(DADO_DE_BAJA)", "(OTRO)");
            return text;
        }
    }
    private static Actor login(String alias) throws Exception {
        var actor = new Actor();
        assertThat(actor.send("/api/v1.0/dev/mock/session", "POST", "{\"alias\":\"" + alias + "\"}", actor.csrf()).statusCode()).isEqualTo(204);
        return actor;
    }
    private static class Actor {
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(3)).build();
        String csrf() throws Exception {
            return JSON.readTree(send("/api/v1.0/dev/mock/csrf", "GET", null, null).body()).path("token").asText();
        }
        HttpResponse<byte[]> generate(List<Long> ids) throws Exception { return post(JSON.writeValueAsString(Map.of("participationIds", ids))); }
        HttpResponse<byte[]> post(String body) throws Exception { return send(PATH, "POST", body, csrf()); }
        HttpResponse<byte[]> send(String path, String method, String body, String csrf) throws Exception {
            var request = HttpRequest.newBuilder(origin.resolve(path)).timeout(Duration.ofSeconds(30));
            if (csrf != null) request.header("X-XSRF-TOKEN", csrf);
            if (body != null) request.header("Content-Type", "application/json");
            return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
