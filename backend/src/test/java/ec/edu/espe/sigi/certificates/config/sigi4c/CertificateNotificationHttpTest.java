/**
 * Archivo: CertificateNotificationHttpTest.java. Modulo: certificados.
 * Flujo HTTP/H2 real de avisos, lectura por usuario y aislamiento de permisos/sesion.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.*;
import ec.edu.espe.sigi.certificates.core.service.administration.CertificateNotificationService;
import org.junit.jupiter.api.*;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

class CertificateNotificationHttpTest {
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final String NOTICES="/api/v1.0/private/certificate-notifications";
    private static final String CASES="/api/v1.0/private/administrative-cases";
    private ConfigurableApplicationContext context;
    private URI origin;
    private JdbcTemplate jdbc;
    private Actor analyst,director,other;
    private long caseId,requestId;
    @BeforeEach void open() throws Exception {
        context=Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE},new MockEnvironment(),0);
        origin=URI.create("http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort());
        jdbc=new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner);
        analyst=login("analista-uno"); director=login("director-demo"); other=login("analista-dos");
        var response=analyst.send("POST","/api/v1.0/private/reception/cases","""
            {"personId":7701,"sender":"external@example.test","subject":"Avisos del prototipo",
             "summary":"Correo sintetico","receivedAt":"2026-01-01T09:00:00-05:00","participationIds":[8301,8302]}
            """,analyst.csrf(),UUID.randomUUID().toString());
        assertThat(response.statusCode()).isEqualTo(201);
        var body=JSON.readTree(response.body());
        caseId=body.path("caseId").asLong();
        requestId=body.path("requests").get(0).path("requestId").asLong();
        assertThat(analyst.post(CASES+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(200);
    }
    @AfterEach void close() { if(context!=null) context.close(); }
    private String request(long id) { return CASES+"/"+caseId+"/requests/"+id; }
    private String signature(long id) { return "/api/v1.0/private/director/cases/"+caseId+"/requests/"+id+"/signature"; }
    private String approve(long id) throws Exception {
        var result=analyst.post(request(id)+"/reviews","{\"resolution\":\"EMITIR\",\"reason\":\"Revision sintetica\"}");
        assertThat(result.statusCode()).isEqualTo(200);
        var body=JSON.readTree(result.body());
        assertThat(body.path("state").asText()).isEqualTo("APROBADA");
        return "{\"expectedReviewId\":"+body.path("reviews").get(0).path("reviewId").asLong()+"}";
    }
    private JsonNode inbox(Actor actor) throws Exception {
        var response=actor.get(NOTICES); assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        return JSON.readTree(response.body());
    }
    @Test void actualExternalFlowProducesOnePendingThenOneSignedNoticeAndReadingSurvivesRelogin() throws Exception {
        assertThat(inbox(director).path("total").asLong()).isZero();
        String input=approve(requestId);
        var pending=inbox(director);
        assertThat(pending.path("total").asLong()).isEqualTo(1);
        assertThat(pending.path("items").get(0).path("kind").asText()).isEqualTo("PENDING_SIGNATURE");
        assertThat(pending.path("items").get(0).path("caseId").asLong()).isEqualTo(caseId);
        assertThat(inbox(analyst).path("total").asLong()).isZero();
        assertThat(analyst.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(404);
        assertThat(director.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(403);
        assertThat(inbox(director).path("total").asLong()).isEqualTo(1);
        assertThat(director.post(signature(requestId),input).statusCode()).isEqualTo(200);
        assertThat(director.post(signature(requestId),input).statusCode()).isEqualTo(200);
        assertThat(inbox(director).path("total").asLong()).isZero();
        var signed=inbox(analyst);
        assertThat(signed.path("total").asLong()).isEqualTo(1);
        assertThat(signed.path("items").size()).isEqualTo(1);
        assertThat(signed.path("items").get(0).path("kind").asText()).isEqualTo("SIGNED_CERTIFICATE");
        assertThat(signed.path("items").get(0).path("message").asText()).contains("caso "+caseId,"PDF");
        var pdf=analyst.get(request(requestId)+"/certificate.pdf");
        assertThat(pdf.statusCode()).isEqualTo(200);
        assertThat(new String(pdf.body(),0,5,java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(analyst.send("POST",NOTICES+"/"+requestId+"/read","{}",null,null).statusCode()).isEqualTo(403);
        assertThat(analyst.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(204);
        assertThat(analyst.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(204);
        assertThat(inbox(login("analista-uno")).path("total").asLong()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_NOTIFICATION_READ",Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION",Long.class)).isEqualTo(1);
        assertThat(JSON.readTree(analyst.get(request(requestId)+"/reviews").body()).path("state").asText()).isEqualTo("EMITIDA");
    }
    @Test void noticesAreScopedToTheResponsibleAnalystAndReadMarksArePerUser() throws Exception {
        assertThat(director.post(signature(requestId),approve(requestId)).statusCode()).isEqualTo(200);
        assertThat(inbox(other).path("total").asLong()).isZero();
        assertThat(other.post(NOTICES+"/"+requestId+"/read","{\"actorId\":7603}").statusCode()).isEqualTo(404);
        assertThat(analyst.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(204);
        // Solo esta H2 de prueba: simular cambio de responsable para comprobar la clave por usuario.
        jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET id_analista=7604 WHERE id_caso=?",caseId);
        assertThat(inbox(analyst).path("total").asLong()).isZero();
        assertThat(inbox(other).path("total").asLong()).isEqualTo(1);
        assertThat(analyst.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(404);
        assertThat(other.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_NOTIFICATION_READ",Long.class)).isEqualTo(2);
    }
    @Test void twoRequestsInOneCaseAreDistinctAndReplayingSignatureDoesNotDuplicateNotices() throws Exception {
        long second=jdbc.queryForObject("""
            SELECT id_solicitud FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO WHERE id_caso=? AND id_solicitud<>?
            """,Long.class,caseId,requestId);
        String firstReview=approve(requestId),secondReview=approve(second);
        assertThat(inbox(director).path("total").asLong()).isEqualTo(2);
        for(long id:List.of(requestId,second)) {
            String review=id==requestId?firstReview:secondReview;
            assertThat(director.post(signature(id),review).statusCode()).isEqualTo(200);
        }
        assertThat(inbox(analyst).path("total").asLong()).isEqualTo(2);
        assertThat(director.post(signature(requestId),firstReview).statusCode()).isEqualTo(200);
        assertThat(analyst.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(204);
        var remaining=inbox(analyst);
        assertThat(remaining.path("total").asLong()).isEqualTo(1);
        assertThat(remaining.path("items").get(0).path("requestId").asLong()).isEqualTo(second);
        assertThat(analyst.post(CASES+"/"+caseId+"/close","{}").statusCode()).isEqualTo(200);
        assertThat(inbox(analyst).path("total").asLong()).isEqualTo(1); // Cerrar no equivale a leer.
    }
    @Test void requiresSessionExistingPermissionsAndLiveRoleAndCannotReadAnUnknownNotice() throws Exception {
        assertThat(new Actor().get(NOTICES).statusCode()).isEqualTo(401);
        for(String alias:List.of("docente-carlos","director-fernando","analista-paula")) {
            var actor=login(alias);
            assertThat(actor.get(NOTICES).statusCode()).isEqualTo(403);
            assertThat(actor.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(403);
        }
        assertThat(analyst.post(NOTICES+"/999999/read","{}").statusCode()).isEqualTo(404);
        jdbc.update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7603");
        assertThat(analyst.get(NOTICES).statusCode()).isEqualTo(403);
        assertThat(analyst.post(NOTICES+"/"+requestId+"/read","{}").statusCode()).isEqualTo(403);
    }
    @Test void concurrentReadRequestsKeepOneMarkWithoutChangingSignatureOrCertificate() throws Exception {
        assertThat(director.post(signature(requestId),approve(requestId)).statusCode()).isEqualTo(200);
        var second=login("analista-uno");
        var pool=Executors.newFixedThreadPool(2); var gate=new CountDownLatch(1);
        String aToken=analyst.csrf(),bToken=second.csrf(),path=NOTICES+"/"+requestId+"/read";
        var signatureBefore=jdbc.queryForMap("SELECT id_revision,actor_id,confirmed_at,id_certificado FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION WHERE id_solicitud=?",requestId);
        try {
            var a=pool.submit(()->{gate.await();return analyst.send("POST",path,"{}",aToken,null);});
            var b=pool.submit(()->{gate.await();return second.send("POST",path,"{}",bToken,null);});
            gate.countDown();
            assertThat(a.get(20,TimeUnit.SECONDS).statusCode()).isEqualTo(204);
            assertThat(b.get(20,TimeUnit.SECONDS).statusCode()).isEqualTo(204);
        } finally { pool.shutdownNow(); }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.DEMO_NOTIFICATION_READ",Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT id_revision,actor_id,confirmed_at,id_certificado FROM SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION WHERE id_solicitud=?",requestId)).isEqualTo(signatureBefore);
    }
    @Test void normalH2HostDoesNotAssembleNotifications() {
        try(var normal=Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.ENABLE},new MockEnvironment(),0)) {
            assertThat(normal.getBeansOfType(CertificateNotificationService.class)).isEmpty();
        }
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
