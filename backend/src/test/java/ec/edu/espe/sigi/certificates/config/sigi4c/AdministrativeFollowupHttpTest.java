package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class AdministrativeFollowupHttpTest {
    private ConfigurableApplicationContext context;
    private URI origin;
    private long caseId, book, project, publication, observed;
    private Actor director, analyst;
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final String CASES="/api/v1.0/private/administrative-cases";
    @BeforeEach void open() throws Exception {
        context=Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE},new MockEnvironment(),0);
        origin=URI.create("http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort());
        director=login("director-demo");
        analyst=login("analista-uno");
        var created=analyst.send("POST","/api/v1.0/private/reception/cases","""
                {"personId":7701,"sender":"external@example.test","subject":"Tres certificados",
                "summary":"Solicitud manual","receivedAt":"2026-01-01T09:00:00-05:00","participationIds":[8301,8302,8303]}
                """,analyst.csrf(),UUID.randomUUID().toString());
        assertThat(created.statusCode()).isEqualTo(201);
        var receipt=JSON.readTree(created.body()); caseId=receipt.path("caseId").asLong();
        for(var request:receipt.path("requests")) switch(request.path("participationId").asInt()) {
            case 8301 -> project=request.path("requestId").asLong();
            case 8302 -> book=request.path("requestId").asLong();
            case 8303 -> publication=request.path("requestId").asLong();
        }
        assertThat(analyst.post(CASES+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(200);
        assertThat(analyst.post(request(project)+"/reviews","{\"resolution\":\"EMITIR\"}").statusCode()).isEqualTo(200);
        sign(project);
        var observation=analyst.post(request(book)+"/reviews","{\"resolution\":\"OBSERVAR\",\"reason\":\"Motivo original\"}");
        assertThat(observation.statusCode()).isEqualTo(200);
        observed=JSON.readTree(observation.body()).path("reviews").get(0).path("reviewId").asLong();
        assertThat(analyst.post(request(publication)+"/reviews","{\"resolution\":\"NO_EMITIR\",\"reason\":\"Decisión manual\"}").statusCode()).isEqualTo(200);
    }
    @AfterEach void close() { if(context!=null) context.close(); }
    private String request(long id) { return CASES+"/"+caseId+"/requests/"+id; }
    private String input() { return "{\"observedReviewId\":"+observed+",\"reference\":\"CORREO-ACL-1\",\"summary\":\"Se precisan los datos del libro\"}"; }
    private String second() { return "{\"resolution\":\"EMITIR\",\"reason\":\"Segunda revisión\",\"expectedReviewId\":"+observed+"}"; }
    private void sign(long id) throws Exception {
        var history=JSON.readTree(analyst.get(request(id)+"/reviews").body()).path("reviews");
        long review=history.get(history.size()-1).path("reviewId").asLong();
        assertThat(director.post("/api/v1.0/private/director/cases/"+caseId+"/requests/"+id+"/signature",
                "{\"expectedReviewId\":"+review+"}").statusCode()).isEqualTo(200);
    }
    @Test void completesClarificationSecondReviewAndExplicitClosureWithFourReviewsAndTwoExternalPdfs() throws Exception {
        var before=JSON.readTree(analyst.get(CASES+"/"+caseId).body()).path("caseInfo");
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(409);
        var context=analyst.get(request(book)+"/clarification"); assertThat(context.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(context.body()).path("observedReason").asText()).isEqualTo("Motivo original");
        var clarification=analyst.send("POST",request(book)+"/clarification",input(),analyst.csrf(),UUID.randomUUID().toString());
        assertThat(clarification.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(clarification.body()).path("state").asText()).isEqualTo("EN_REVISION");
        var history=JSON.readTree(analyst.get(request(book)+"/reviews").body());
        assertThat(history.path("reviews").size()).isEqualTo(1);
        assertThat(history.path("reviews").get(0).path("reason").asText()).isEqualTo("Motivo original");
        assertThat(history.path("clarification").path("reference").asText()).isEqualTo("CORREO-ACL-1");
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(409);
        var emitted=analyst.post(request(book)+"/reviews",second()); assertThat(emitted.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(emitted.body()).path("reviews").findValuesAsText("resolution")).containsExactly("OBSERVAR","EMITIR");
        assertThat(JSON.readTree(emitted.body()).path("state").asText()).isEqualTo("APROBADA");
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(409);
        sign(book);
        var ready=JSON.readTree(analyst.get(CASES+"/"+caseId).body()).path("caseInfo");
        assertThat(ready.path("state").asText()).isEqualTo("EN_REVISION"); // Sin cierre automatico.
        var closed=analyst.post(CASES+"/"+caseId+"/close","{}"); assertThat(closed.statusCode()).isEqualTo(200);
        var info=JSON.readTree(closed.body()).path("caseInfo");
        assertThat(info.path("state").asText()).isEqualTo("CERRADO"); assertThat(info.path("closedAt").isTextual()).isTrue();
        for(String field:List.of("receivedAt","assignedAt","startedAt")) assertThat(info.path(field)).isEqualTo(before.path(field));
        assertThat(JSON.readTree(analyst.post(CASES+"/"+caseId+"/close","{}").body())).isEqualTo(JSON.readTree(closed.body()));
        assertThat(analyst.post(request(book)+"/reviews",second()).statusCode()).isEqualTo(409);
        for(long id:List.of(project,book)) {
            var pdf=login("analista-uno").get(request(id)+"/certificate.pdf"); assertThat(pdf.statusCode()).isEqualTo(200);
            try(var document=Loader.loadPDF(pdf.body())) {
                String text=new PDFTextStripper().getText(document).replaceAll("\\s+"," ");
                assertThat(text).contains("Andrés Esteban Sánchez Herrera").doesNotContain("Andrea Belén Salazar Mora");
                if(id==book) assertThat(text).contains("Libro integral sin proyecto","SYNTHETIC-ISBN");
            }
        }
        assertThat(director.get(CASES+"/"+caseId).statusCode()).isEqualTo(403);
        assertThat(JSON.readTree(analyst.get(request(book)+"/reviews").body()).path("reviews").size()).isEqualTo(2);
        var jdbc=new JdbcTemplate(this.context.getBean(Sigi4cHttpStore.class).owner);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.REVISION_ADMINISTRATIVA r JOIN SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
                ON s.id_solicitud=r.id_solicitud WHERE s.id_caso=?
                """,Long.class,caseId)).isEqualTo(4);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO c JOIN SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
                ON s.id_solicitud=c.id_solicitud WHERE s.id_caso=?
                """,Long.class,caseId)).isEqualTo(2);
    }
    @Test void recognizesExactClarificationReplayAndRejectsContradictoryOrStaleCommands() throws Exception {
        var key=UUID.randomUUID().toString();
        var first=analyst.send("POST",request(book)+"/clarification",input(),analyst.csrf(),key);
        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(analyst.send("POST",request(book)+"/clarification",input(),analyst.csrf(),key).body())).isEqualTo(JSON.readTree(first.body()));
        assertThat(analyst.send("POST",request(book)+"/clarification",input().replace("CORREO-ACL-1","OTRO"),analyst.csrf(),key).statusCode()).isEqualTo(409);
        assertThat(analyst.send("POST",request(book)+"/clarification",input(),analyst.csrf(),UUID.randomUUID().toString()).statusCode()).isEqualTo(409);
        assertThat(JSON.readTree(analyst.post(request(book)+"/reviews","{\"resolution\":\"OBSERVAR\",\"reason\":\"Motivo original\"}").body()).path("reviews").size()).isEqualTo(1);
        assertThat(analyst.post(request(book)+"/reviews","{\"resolution\":\"EMITIR\"}").statusCode()).isEqualTo(409);
        var second=analyst.post(request(book)+"/reviews",second()); assertThat(second.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(analyst.post(request(book)+"/reviews",second()).body())).isEqualTo(JSON.readTree(second.body()));
        assertThat(analyst.post(request(book)+"/reviews",second().replace("Segunda revisión","Cambio")).statusCode()).isEqualTo(409);
    }
    @ParameterizedTest @ValueSource(strings={"director-demo","analista-dos","docente-carlos"})
    void onlyAssignedAnalystCanClarifyOrAttemptClosing(String alias) throws Exception {
        var actor=login(alias);
        int clarificationExpected=alias.equals("analista-dos") ? 404 : 403;
        assertThat(actor.get(request(book)+"/clarification").statusCode()).isEqualTo(clarificationExpected);
        assertThat(actor.send("POST",request(book)+"/clarification",input(),actor.csrf(),UUID.randomUUID().toString()).statusCode()).isEqualTo(clarificationExpected);
        int expected=alias.equals("analista-uno") ? 409 : alias.equals("analista-dos") ? 404 : 403;
        assertThat(actor.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(expected);
    }
    @Test void requiresCsrfStrictBodiesAndSpecificDirectorAndCloserCapabilities() throws Exception {
        String url=request(book)+"/clarification", key=UUID.randomUUID().toString();
        assertThat(analyst.send("POST",url,input(),null,key).statusCode()).isEqualTo(403);
        assertThat(analyst.send("POST",url,input(),analyst.csrf(),null).statusCode()).isEqualTo(400);
        assertThat(analyst.send("POST",url,input().replace("\"reference\":","\"actorId\":7602,\"reference\":"),analyst.csrf(),key).statusCode()).isEqualTo(400);
        assertThat(analyst.send("POST",request(publication)+"/clarification",input(),analyst.csrf(),key).statusCode()).isEqualTo(409);
        assertThat(analyst.send("POST",CASES+"/9601/requests/"+book+"/clarification",input(),analyst.csrf(),key).statusCode()).isEqualTo(404);
        assertThat(director.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(403);
        assertThat(analyst.send("POST",CASES+"/"+caseId+"/close","{}",null,null).statusCode()).isEqualTo(403);
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{\"closedAt\":\"2026-01-01\"}").statusCode()).isEqualTo(400);
        assertThat(new Actor().get(url).statusCode()).isEqualTo(401);
    }
    @Test void roleRevocationInvalidatesClarificationAndClosureWithinExistingSessions() throws Exception {
        var jdbc=new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner);
        jdbc.update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7602");
        assertThat(director.send("POST",request(book)+"/clarification",input(),director.csrf(),UUID.randomUUID().toString()).statusCode()).isEqualTo(403);
        jdbc.update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7603");
        assertThat(analyst.send("POST",request(book)+"/clarification",input(),analyst.csrf(),UUID.randomUUID().toString()).statusCode()).isEqualTo(403);
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(403);
    }
    private Actor login(String alias) throws Exception {
        var actor=new Actor(); assertThat(actor.post("/api/v1.0/dev/mock/session","{\"alias\":\""+alias+"\"}").statusCode()).isEqualTo(204); return actor;
    }
    private class Actor {
        final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();
        String csrf() throws Exception { return JSON.readTree(get("/api/v1.0/dev/mock/csrf").body()).path("token").asText(); }
        HttpResponse<byte[]> get(String path) throws Exception { return send("GET",path,null,null,null); }
        HttpResponse<byte[]> post(String path,String body) throws Exception { return send("POST",path,body,csrf(),null); }
        HttpResponse<byte[]> send(String method,String path,String body,String csrf,String key) throws Exception {
            var request=HttpRequest.newBuilder(origin.resolve(path)).timeout(Duration.ofSeconds(20));
            if(body!=null) request.header("Content-Type","application/json");
            if(csrf!=null) request.header("X-XSRF-TOKEN",csrf); if(key!=null) request.header("Idempotency-Key",key);
            return client.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
