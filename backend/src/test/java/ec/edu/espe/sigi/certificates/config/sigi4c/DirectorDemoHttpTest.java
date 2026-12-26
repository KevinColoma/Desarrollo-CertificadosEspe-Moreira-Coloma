/**
 * Archivo: DirectorDemoHttpTest.java. Modulo: certificados.
 * HTTP/H2 propios: firma, concurrencia, rollback, permisos y cifras del panel.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.*;
import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO.Confirm;
import ec.edu.espe.sigi.certificates.core.repository.administration.*;
import ec.edu.espe.sigi.certificates.core.service.administration.DirectorDemoService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.*;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.mock.env.MockEnvironment;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DirectorDemoHttpTest {
    private ConfigurableApplicationContext context;
    private URI origin;
    private JdbcTemplate jdbc;
    private Actor analyst, director;
    private long caseId, requestId;
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final String CASES="/api/v1.0/private/administrative-cases";
    private static final String DIRECTOR="/api/v1.0/private/director";
    private static final String INPUT="""
        {"personId":7701,"sender":"external@example.test","subject":"Proyecto externo",
         "summary":"Correo sintetico","receivedAt":"2026-01-01T09:00:00-05:00","participationIds":[8301]}
        """;
    @BeforeEach void open() throws Exception {
        context=Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE},new MockEnvironment(),0);
        origin=URI.create("http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort());
        jdbc=new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner);
        analyst=login("analista-uno"); director=login("director-demo");
        var created=analyst.send("POST","/api/v1.0/private/reception/cases",INPUT,analyst.csrf(),UUID.randomUUID().toString());
        assertThat(created.statusCode()).isEqualTo(201);
        var body=JSON.readTree(created.body()); caseId=body.path("caseId").asLong();
        requestId=body.path("requests").get(0).path("requestId").asLong();
    }
    @AfterEach void close() { if(context!=null) context.close(); }
    private String request() { return CASES+"/"+caseId+"/requests/"+requestId; }
    private String signature() { return DIRECTOR+"/cases/"+caseId+"/requests/"+requestId+"/signature"; }
    private JsonNode approve() throws Exception {
        assertThat(analyst.post(CASES+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(200);
        var response=analyst.post(request()+"/reviews","{\"resolution\":\"EMITIR\",\"reason\":\"Ensayo\"}");
        assertThat(response.statusCode()).isEqualTo(200); return JSON.readTree(response.body());
    }
    private String confirm(JsonNode history) { return "{\"expectedReviewId\":"+history.path("reviews").get(0).path("reviewId").asLong()+"}"; }
    @Test void analystRegistersOwnCaseAndFavorableReviewWaitsForDirectorWithoutPdfOrClosure() throws Exception {
        var detail=JSON.readTree(analyst.get(CASES+"/"+caseId).body()).path("caseInfo");
        assertThat(detail.path("state").asText()).isEqualTo("ASIGNADO");
        assertThat(detail.path("analystId").asLong()).isEqualTo(7603);
        assertThat(detail.path("assignerId").asLong()).isEqualTo(7603);
        assertThat(detail.path("assignedAt").isTextual()).isTrue();
        var approved=approve();
        assertThat(approved.path("state").asText()).isEqualTo("APROBADA");
        assertThat(approved.path("certificate").isNull()).isTrue();
        assertThat(analyst.get(request()+"/certificate.pdf").statusCode()).isEqualTo(400);
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(409);
        var pending=JSON.readTree(director.get(DIRECTOR+"/pending-signatures").body());
        assertThat(pending.path("totalElements").asLong()).isEqualTo(1);
        assertThat(pending.path("content").get(0).path("reviewId")).isEqualTo(approved.path("reviews").get(0).path("reviewId"));
        assertThat(JSON.readTree(director.post(signature(),confirm(approved)).body()).path("confirmedBy").asLong()).isEqualTo(7602);
        var finalHistory=JSON.readTree(analyst.get(request()+"/reviews").body());
        assertThat(finalHistory.path("state").asText()).isEqualTo("EMITIDA");
        assertThat(finalHistory.path("signature").path("confirmedAt").isTextual()).isTrue();
        assertThat(finalHistory.path("reviews").size()).isEqualTo(1); // Director no agrega revision de analista.
        assertThat(analyst.get(request()+"/certificate.pdf").statusCode()).isEqualTo(200);
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(200);
        assertThat(director.post(signature(),confirm(approved)).statusCode()).isEqualTo(200); // Replay tras cierre.
    }
    @Test void directorSeesRelevantDetailAndUnsignedPreviewBeforeConfirmingSignature() throws Exception {
        var approved = approve();
        String detailUrl = DIRECTOR + "/pending-signatures/" + caseId + "/requests/" + requestId;
        assertThat(analyst.get(detailUrl).statusCode()).isEqualTo(403);
        assertThat(analyst.get(detailUrl + "/preview.pdf").statusCode()).isEqualTo(403);
        assertThat(new Actor().get(detailUrl).statusCode()).isEqualTo(401);
        var detail = JSON.readTree(director.get(detailUrl).body());
        assertThat(detail.path("caseInfo").path("applicantName").asText()).isEqualTo("Andrés Esteban Sánchez Herrera");
        assertThat(detail.path("summary").asText()).isEqualTo("Correo sintetico");
        assertThat(detail.path("request").path("participationId").asLong()).isEqualTo(8301);
        assertThat(detail.path("request").path("category").asText()).isEqualTo("PROYECTO");
        assertThat(detail.path("request").path("title").asText()).isEqualTo("Proyecto integral");
        assertThat(detail.path("request").path("state").asText()).isEqualTo("APROBADA");
        assertThat(detail.path("reviews").get(0).path("reason").asText()).isEqualTo("Ensayo");
        var preview = director.get(detailUrl + "/preview.pdf");
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(preview.headers().firstValue("content-type")).hasValue("application/pdf");
        assertThat(preview.headers().firstValue("content-disposition").orElseThrow()).contains("inline");
        try (var pdf = Loader.loadPDF(preview.body())) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            var text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("VISTA PREVIA", "Firma por confirmar", "SIN VALIDEZ INSTITUCIONAL",
                    "Andrés Esteban Sánchez Herrera", "Proyecto integral").doesNotContain("DOCUMENTO DE DEMOSTRACIÓN");
        }
        assertThat(director.post(signature(), confirm(approved)).statusCode()).isEqualTo(200);
        String requestUrl = request();
        var analystPreview = analyst.get(requestUrl + "/certificate-preview.pdf");
        assertThat(analystPreview.statusCode()).isEqualTo(200);
        assertThat(analystPreview.headers().firstValue("X-Certificate-Document-Mode")).hasValue("preview");
        try (var pdf = Loader.loadPDF(analystPreview.body())) {
            var text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("VISTA PREVIA", "Patricia Mónica Cevallos Núñez",
                    "Firma pendiente de adjuntar en la descarga").doesNotContain("DOCUMENTO DE DEMOSTRACIÓN");
        }
        var finalPdf = analyst.get(requestUrl + "/certificate.pdf");
        assertThat(finalPdf.statusCode()).isEqualTo(200);
        try (var pdf = Loader.loadPDF(finalPdf.body())) {
            var text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("DOCUMENTO DE DEMOSTRACIÓN", "Patricia Mónica Cevallos Núñez",
                    "Fecha de firma:").doesNotContain("VISTA PREVIA");
        }
    }
    @Test void directorCannotReceiveAssignReviewClarifyDownloadOrCloseAndAnalystsCannotSignOrReadDashboard() throws Exception {
        assertThat(director.send("POST","/api/v1.0/private/reception/cases",INPUT,director.csrf(),UUID.randomUUID().toString()).statusCode()).isEqualTo(403);
        assertThat(director.get("/api/v1.0/private/reception/applicant?identification=SYNTHETIC-EXT-1").statusCode()).isEqualTo(403);
        for(String path:List.of(CASES+"/"+caseId+"/assignment",CASES+"/"+caseId+"/start-attention",
                request()+"/reviews",request()+"/clarification",CASES+"/"+caseId+"/close"))
            assertThat(director.post(path,"{}").statusCode()).as(path).isEqualTo(403);
        assertThat(director.get(request()+"/reviews").statusCode()).isEqualTo(403);
        assertThat(director.get(request()+"/certificate.pdf").statusCode()).isEqualTo(403);
        var approved=approve();
        for(String alias:List.of("analista-uno","analista-dos","docente-carlos","director-fernando")) {
            var actor=login(alias);
            assertThat(actor.post(signature(),confirm(approved)).statusCode()).isEqualTo(403);
            assertThat(actor.get(DIRECTOR+"/dashboard").statusCode()).isEqualTo(403);
            assertThat(actor.get(DIRECTOR+"/pending-signatures").statusCode()).isEqualTo(403);
        }
        assertThat(login("analista-dos").get(CASES+"/"+caseId).statusCode()).isEqualTo(404);
    }
    @Test void replayAfterReloginAndConcurrentClicksKeepOneCertificateReceiptAndDate() throws Exception {
        var approved=approve(); String body=confirm(approved);
        var second=login("director-demo");
        String csrfA=director.csrf(),csrfB=second.csrf();
        var pool=Executors.newFixedThreadPool(2); var gate=new CountDownLatch(1);
        try {
            var a=pool.submit(() -> { gate.await(); return director.send("POST",signature(),body,csrfA,null); });
            var b=pool.submit(() -> { gate.await(); return second.send("POST",signature(),body,csrfB,null); });
            gate.countDown();
            var one=a.get(20,TimeUnit.SECONDS); var two=b.get(20,TimeUnit.SECONDS);
            assertThat(one.statusCode()).isEqualTo(200); assertThat(two.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(one.body())).isEqualTo(JSON.readTree(two.body()));
            assertThat(JSON.readTree(login("director-demo").post(signature(),body).body())).isEqualTo(JSON.readTree(one.body()));
        } finally { pool.shutdownNow(); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO WHERE id_solicitud=?",Long.class,requestId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION",Long.class)).isEqualTo(1);
        assertThat(JSON.readTree(analyst.post(request()+"/reviews","{\"resolution\":\"EMITIR\",\"reason\":\"Ensayo\"}").body())
                .path("reviews").size()).isEqualTo(1);
        assertThat(JSON.readTree(director.get(DIRECTOR+"/pending-signatures").body()).path("totalElements").asLong()).isZero();
    }
    @Test void requiresSessionCsrfExactReviewAndStrictBodyAndRevalidatesRole() throws Exception {
        var approved=approve(); String body=confirm(approved);
        assertThat(new Actor().get(DIRECTOR+"/pending-signatures").statusCode()).isEqualTo(401);
        assertThat(director.send("POST",signature(),body,null,null).statusCode()).isEqualTo(403);
        for(String invalid:List.of("{}", "null","{\"expectedReviewId\":0}","{\"expectedReviewId\":\"13000\"}",
                "{\"expectedReviewId\":13000.5}",body.replace("}",",\"actorId\":7603}"),
                body.replace("}",",\"confirmedAt\":\"2026-01-01\"}"),body+" {}"))
            assertThat(director.post(signature(),invalid).statusCode()).as(invalid).isEqualTo(400);
        assertThat(director.post(signature(),"{\"expectedReviewId\":9999}").statusCode()).isEqualTo(409);
        assertThat(director.post(DIRECTOR+"/cases/9601/requests/"+requestId+"/signature",body).statusCode()).isEqualTo(404);
        assertThat(director.post(DIRECTOR+"/cases/"+caseId+"/requests/9101/signature",body).statusCode()).isEqualTo(404);
        jdbc.update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7602");
        assertThat(director.post(signature(),body).statusCode()).isEqualTo(403);
        assertThat(director.get(DIRECTOR+"/dashboard").statusCode()).isEqualTo(403);
        assertThat(JSON.readTree(analyst.get(request()+"/reviews").body()).path("state").asText()).isEqualTo("APROBADA");
    }
    @Test void refusesSignatureBeforeApprovalAndAfterNegativeDecision() throws Exception {
        assertThat(director.post(signature(),"{\"expectedReviewId\":13000}").statusCode()).isEqualTo(409);
        analyst.post(CASES+"/"+caseId+"/start-attention","{}");
        var denied=JSON.readTree(analyst.post(request()+"/reviews","{\"resolution\":\"NO_EMITIR\",\"reason\":\"Ensayo\"}").body());
        assertThat(director.post(signature(),confirm(denied)).statusCode()).isEqualTo(409);
    }
    @Test void dashboardCountsStoredStatesOnceAndKeepsUnassignedDepartmentsVisible() throws Exception {
        var response=director.get(DIRECTOR+"/dashboard");
        assertThat(response.statusCode()).isEqualTo(200);
        var data=JSON.readTree(response.body());
        assertThat(data.path("totalProjects").asLong()).isEqualTo(8);
        assertThat(data.path("finishedProjects").asLong()).isEqualTo(4);
        assertThat(data.path("ongoingProjects").asLong()).isEqualTo(4);
        assertThat(data.path("departments").size()).isEqualTo(5);
        assertThat(data.path("departments").findValuesAsText("department")).containsExactly(
                "Computación","Eléctrica","Exactas","Mecánica","Seguridad");
        assertThat(data.path("departments").findValuesAsText("projects")).containsExactly("2","2","1","2","1");
        assertThat(data.size()).isEqualTo(8); // Tres KPI de proyectos, distribucion y cinco bloques ampliados.
        assertThat(data.path("categories").size()).isEqualTo(5);
        assertThat(data.path("categories").findValuesAsText("key")).containsExactly(
                "PROYECTOS", "LIBROS", "PUBLICACIONES", "GRUPOS", "REDES");
        assertThat(data.path("productionByDepartment").size()).isGreaterThanOrEqualTo(5);
        assertThat(data.path("publicationsByYear").size()).isGreaterThanOrEqualTo(4);
        assertThat(data.path("publicationsByQuartile").size()).isGreaterThanOrEqualTo(4);
        // Datos nuevos exclusivos de esta H2: EN_CIERRE no equivale a finalizado.
        jdbc.update("""
            INSERT INTO SIGI4C_OWNER.PROYECTO_INVESTIGACION (id_proyecto,codigo,nombre,estado)
            VALUES (8890,'TEST-DASHBOARD','Proyecto de prueba','EN_CIERRE')
            """);
        data=JSON.readTree(director.get(DIRECTOR+"/dashboard").body());
        assertThat(data.path("totalProjects").asLong()).isEqualTo(9);
        assertThat(data.path("finishedProjects").asLong()).isEqualTo(4);
        assertThat(data.path("ongoingProjects").asLong()).isEqualTo(4);
        assertThat(data.path("departments").findValuesAsText("department")).contains("Sin departamento");
        jdbc.update("UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION SET estado='LIQUIDADO' WHERE id_proyecto=8890");
        assertThat(JSON.readTree(director.get(DIRECTOR+"/dashboard").body()).path("finishedProjects").asLong()).isEqualTo(5);
    }
    @Test void signatureFailureRollsBackCertificateReceiptAndStateTogether() throws Exception {
        var approved=approve(); long review=approved.path("reviews").get(0).path("reviewId").asLong();
        var source=context.getBean(Sigi4cHttpStore.class).owner;
        var repo=spy(new JdbcDirectorDemoRepository(source));
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("forced after receipt"); })
                .when(repo).insertSignature(anyLong(),anyLong(),anyLong(),any());
        var service=new DirectorDemoService(repo,new JdbcAdministrativeCaseRepository(source),
                new JdbcExternalReviewRepository(source,true),() -> 7602,() -> 7602,
                new JdbcTransactionManager(source),Clock.systemUTC());
        assertThatThrownBy(() -> service.confirm(caseId,requestId,new Confirm(review))).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT estado FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO WHERE id_solicitud=?",String.class,requestId)).isEqualTo("APROBADA");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO WHERE id_solicitud=?",Long.class,requestId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION",Long.class)).isZero();
        assertThat(director.post(signature(),confirm(approved)).statusCode()).isEqualTo(200);
    }
    @Test void signatureAndCloseRacingNeverCloseAPendingRequestOrDuplicateAnEmission() throws Exception {
        var approved=approve(); String body=confirm(approved);
        var other=login("analista-uno"); String csrfA=director.csrf(),csrfB=other.csrf();
        var pool=Executors.newFixedThreadPool(2); var gate=new CountDownLatch(1);
        try {
            var a=pool.submit(() -> { gate.await(); return director.send("POST",signature(),body,csrfA,null); });
            var b=pool.submit(() -> { gate.await(); return other.send("POST",CASES+"/"+caseId+"/close","{}",csrfB,null); });
            gate.countDown(); assertThat(a.get(20,TimeUnit.SECONDS).statusCode()).isEqualTo(200);
            assertThat(b.get(20,TimeUnit.SECONDS).statusCode()).isIn(200,409);
        } finally { pool.shutdownNow(); }
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(analyst.get(request()+"/reviews").body()).path("state").asText()).isEqualTo("EMITIDA");
    }
    @Test void registrationRetryKeepsAnalystAndAssignmentWithoutNewCases() throws Exception {
        // Otro conjunto libre permite probar el recibo sin tocar registros anteriores.
        String input=INPUT.replace("[8301]","[8302]"),key=UUID.randomUUID().toString();
        var first=analyst.send("POST","/api/v1.0/private/reception/cases",input,analyst.csrf(),key);
        var replay=analyst.send("POST","/api/v1.0/private/reception/cases",input,analyst.csrf(),key);
        assertThat(first.statusCode()).isEqualTo(201); assertThat(replay.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(first.body())).isEqualTo(JSON.readTree(replay.body()));
        var stranger=login("analista-dos");
        assertThat(stranger.send("POST","/api/v1.0/private/reception/cases",input,stranger.csrf(),key).statusCode()).isEqualTo(409);
    }
    @Test void failureDuringAutomaticAssociationLeavesNoPartialCaseRequestsOrReceipt() {
        var source=context.getBean(Sigi4cHttpStore.class).owner;
        var cases=spy(new JdbcAdministrativeCaseRepository(source));
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("forced association failure"); })
                .when(cases).assign(anyLong(),anyLong(),anyLong(),any());
        long before=jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO",Long.class);
        var validator=context.getBean(jakarta.validation.Validator.class);
        var service=new ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService(
                new ec.edu.espe.sigi.certificates.core.repository.reception.JdbcReceptionRepository(source,7701),
                () -> 7603,new JdbcTransactionManager(source),Clock.systemUTC(),validator,cases);
        var input=new ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.Create(
                7701L,"external@example.test","Otro libro","Correo de prueba",
                OffsetDateTime.parse("2026-01-01T09:00:00-05:00"),List.of(8302L));
        assertThatThrownBy(() -> service.register(UUID.randomUUID(),input)).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO",Long.class)).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO WHERE id_participacion=8302",Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_RECEPCION_REGISTRO",Long.class)).isEqualTo(1);
    }
    @Test void finalTransitionFailureAlsoRollsBackTheSignatureReceipt() throws Exception {
        var approved=approve(); long review=approved.path("reviews").get(0).path("reviewId").asLong();
        var source=context.getBean(Sigi4cHttpStore.class).owner;
        var reviews=spy(new JdbcExternalReviewRepository(source,true));
        doReturn(0).when(reviews).transition(caseId,requestId,7603,"APROBADA","EMITIDA");
        var service=new DirectorDemoService(new JdbcDirectorDemoRepository(source),
                new JdbcAdministrativeCaseRepository(source),reviews,() -> 7602,() -> 7602,
                new JdbcTransactionManager(source),Clock.systemUTC());
        assertThatThrownBy(() -> service.confirm(caseId,requestId,new Confirm(review))).isInstanceOf(DirectorDemoService.Conflict.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION",Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO WHERE id_solicitud=?",Long.class,requestId)).isZero();
        assertThat(JSON.readTree(analyst.get(request()+"/reviews").body()).path("state").asText()).isEqualTo("APROBADA");
    }
    private Actor login(String alias) throws Exception {
        var actor=new Actor();
        assertThat(actor.post("/api/v1.0/dev/mock/session","{\"alias\":\""+alias+"\"}").statusCode()).isEqualTo(204);
        return actor;
    }
    private class Actor {
        final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(5)).build();
        String csrf() throws Exception { return JSON.readTree(get("/api/v1.0/dev/mock/csrf").body()).path("token").asText(); }
        HttpResponse<byte[]> get(String path) throws Exception { return send("GET",path,null,null,null); }
        HttpResponse<byte[]> post(String path,String body) throws Exception { return send("POST",path,body,csrf(),null); }
        HttpResponse<byte[]> send(String method,String path,String body,String csrf,String key) throws Exception {
            var request=HttpRequest.newBuilder(origin.resolve(path)).timeout(Duration.ofSeconds(20));
            if(body!=null) request.header("Content-Type","application/json");
            if(csrf!=null) request.header("X-XSRF-TOKEN",csrf); if(key!=null) request.header("Idempotency-Key",key);
            return client.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
