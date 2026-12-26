package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalCertificatePdfService;
import ec.edu.espe.sigi.certificates.core.model.certificates.*;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.function.BiFunction;
import static org.assertj.core.api.Assertions.*;

class ExternalReviewHttpTest {
    private ConfigurableApplicationContext context;
    private URI origin;
    private long caseId;
    private final Map<Long,Long> requests=new HashMap<>();
    private Actor analyst;
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final String CASES="/api/v1.0/private/administrative-cases";
    @BeforeEach void open() throws Exception {
        context=Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE},new MockEnvironment(),0);
        origin=URI.create("http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort());
        analyst=login("analista-uno");
        var created=analyst.send("POST","/api/v1.0/private/reception/cases","""
                {"personId":7701,"sender":"external@example.test","subject":"Tres certificados",
                "summary":"Solicitud manual","receivedAt":"2026-01-01T09:00:00-05:00","participationIds":[8301,8302,8303]}
                """,analyst.csrf(),UUID.randomUUID().toString());
        assertThat(created.statusCode()).isEqualTo(201);
        var receipt=JSON.readTree(created.body()); caseId=receipt.path("caseId").asLong();
        receipt.path("requests").forEach(r -> requests.put(r.path("participationId").asLong(),r.path("requestId").asLong()));
        assertThat(analyst.post(CASES+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(200);
    }
    @AfterEach void close() { if(context!=null) context.close(); }
    private String path(long participation) { return CASES+"/"+caseId+"/requests/"+requests.get(participation); }
    private void sign(long participation) throws Exception {
        var history=JSON.readTree(analyst.get(path(participation)+"/reviews").body()).path("reviews");
        long review=history.get(history.size()-1).path("reviewId").asLong();
        assertThat(login("director-demo").post("/api/v1.0/private/director/cases/"+caseId+"/requests/"+requests.get(participation)+"/signature",
                "{\"expectedReviewId\":"+review+"}").statusCode()).isEqualTo(200);
    }
    @Test void emitsObservesAndDeniesWithHistoryAndTheApplicantsPdfKeepingCaseInReview() throws Exception {
        var issued=analyst.post(path(8301)+"/reviews","{\"resolution\":\"EMITIR\",\"reason\":\"Revisión manual\"}");
        assertThat(issued.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(issued.body()).path("state").asText()).isEqualTo("APROBADA");
        assertThat(JSON.readTree(issued.body()).path("certificate").isNull()).isTrue();
        assertThat(analyst.get(path(8301)+"/certificate.pdf").statusCode()).isEqualTo(400);
        sign(8301);
        var observed=analyst.post(path(8302)+"/reviews","{\"resolution\":\"OBSERVAR\",\"reason\":\"Faltan datos del libro\"}");
        var denied=analyst.post(path(8303)+"/reviews","{\"resolution\":\"NO_EMITIR\",\"reason\":\"No corresponde en este ensayo\"}");
        assertThat(observed.statusCode()).isEqualTo(200); assertThat(denied.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(observed.body()).path("state").asText()).isEqualTo("OBSERVADA");
        assertThat(JSON.readTree(denied.body()).path("state").asText()).isEqualTo("DENEGADA");
        for(long participation:List.of(8301L,8302L,8303L)) {
            var history=analyst.get(path(participation)+"/reviews");
            assertThat(history.statusCode()).isEqualTo(200);
            var review=JSON.readTree(history.body()).path("reviews");
            assertThat(review.size()).isEqualTo(1); assertThat(review.get(0).path("analystId").asLong()).isEqualTo(7603);
        }
        var pdf=analyst.get(path(8301)+"/certificate.pdf");
        assertThat(pdf.statusCode()).isEqualTo(200);
        assertThat(pdf.headers().firstValue("Content-Type")).hasValue("application/pdf");
        assertThat(pdf.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(pdf.headers().firstValue("Content-Disposition").orElse("")).contains("attachment","solicitud-");
        try(var document=Loader.loadPDF(pdf.body())) {
            assertThat(new PDFTextStripper().getText(document)).contains("Andrés Esteban Sánchez Herrera","Proyecto integral").doesNotContain("Andrea Belén Salazar Mora");
        }
        assertThat(analyst.get(path(8302)+"/certificate.pdf").statusCode()).isEqualTo(400);
        assertThat(analyst.get(path(8303)+"/certificate.pdf").statusCode()).isEqualTo(400);
        var detail=JSON.readTree(analyst.get(CASES+"/"+caseId).body());
        assertThat(detail.path("caseInfo").path("state").asText()).isEqualTo("EN_REVISION");
        assertThat(detail.path("requests").findValuesAsText("state")).containsExactly("EMITIDA","OBSERVADA","DENEGADA");
        var director=login("director-demo");
        assertThat(director.get(CASES+"/"+caseId).statusCode()).isEqualTo(403);
    }
    @ParameterizedTest @ValueSource(strings={"director-demo","analista-dos","docente-carlos","director-fernando"})
    void deniesReviewHistoryAndDownloadToUnassignedOrUnauthorizedActors(String alias) throws Exception {
        assertThat(analyst.post(path(8301)+"/reviews","{\"resolution\":\"EMITIR\"}").statusCode()).isEqualTo(200);
        var actor=login(alias); int expected=alias.equals("analista-dos") ? 404 : 403;
        assertThat(actor.get(path(8301)+"/reviews").statusCode()).isEqualTo(expected);
        assertThat(actor.post(path(8301)+"/reviews","{\"resolution\":\"NO_EMITIR\",\"reason\":\"Cambio\"}").statusCode()).isEqualTo(expected);
        assertThat(actor.get(path(8301)+"/certificate.pdf").statusCode()).isEqualTo(expected);
    }
    @Test void validatesBodyCsrfSessionAndScopeIncludingInternalRequests() throws Exception {
        assertThat(new Actor().get(path(8301)+"/reviews").statusCode()).isEqualTo(401);
        assertThat(analyst.send("POST",path(8301)+"/reviews","{\"resolution\":\"EMITIR\"}",null,null).statusCode()).isEqualTo(403);
        for(String body:List.of("{\"resolution\":\"OBSERVAR\"}","{\"resolution\":\"NO_EMITIR\",\"reason\":\" \"}",
                "{\"resolution\":\"EMITIR\",\"analystId\":7604}","{\"resolution\":\"EMITIR\",\"reviewedAt\":\"2026-01-01\"}",
                "{\"resolution\":\"APROBADA\"}","{\"resolution\":0}","{\"resolution\":\"EMITIR\",\"reason\":42}"))
            assertThat(analyst.post(path(8301)+"/reviews",body).statusCode()).isEqualTo(400);
        for(String wrong:List.of(CASES+"/"+caseId+"/requests/9102",CASES+"/9601/requests/"+requests.get(8301L))) {
            assertThat(analyst.get(wrong+"/reviews").statusCode()).isEqualTo(404);
            assertThat(analyst.post(wrong+"/reviews","{\"resolution\":\"EMITIR\"}").statusCode()).isEqualTo(404);
            assertThat(analyst.get(wrong+"/certificate.pdf").statusCode()).isEqualTo(404);
        }
    }
    @Test void preservesTheSameReviewOnReplayAndDoesNotPermitSecondReviewOrIncompatibleDecision() throws Exception {
        String decision="{\"resolution\":\"OBSERVAR\",\"reason\":\"Faltan datos\"}";
        var first=analyst.post(path(8302)+"/reviews",decision);
        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(analyst.post(path(8302)+"/reviews",decision).body())).isEqualTo(JSON.readTree(first.body()));
        assertThat(analyst.post(path(8302)+"/reviews","{\"resolution\":\"EMITIR\"}").statusCode()).isEqualTo(409);
        assertThat(JSON.readTree(login("analista-uno").get(path(8302)+"/reviews").body())).isEqualTo(JSON.readTree(first.body()));
    }
    @Test void failedPdfReturns503AndKeepsConfirmedEmissionAndReplayIntact() throws Exception {
        String decision="{\"resolution\":\"EMITIR\"}";
        var first=analyst.post(path(8301)+"/reviews",decision); assertThat(first.statusCode()).isEqualTo(200);
        sign(8301);
        var confirmed=JSON.readTree(analyst.get(path(8301)+"/reviews").body());
        BiFunction<CertificateDocumentMetadata,CertificatePreviewContext,byte[]> broken=(m,c) -> { throw new PdfGenerationException(); };
        ReflectionTestUtils.setField(context.getBean(ExternalCertificatePdfService.class),"generator",broken);
        assertThat(analyst.get(path(8301)+"/certificate.pdf").statusCode()).isEqualTo(503);
        assertThat(JSON.readTree(analyst.get(path(8301)+"/reviews").body())).isEqualTo(confirmed);
        assertThat(JSON.readTree(analyst.post(path(8301)+"/reviews",decision).body())).isEqualTo(confirmed);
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
            if(csrf!=null) request.header("X-XSRF-TOKEN",csrf);
            if(key!=null) request.header("Idempotency-Key",key);
            return client.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
