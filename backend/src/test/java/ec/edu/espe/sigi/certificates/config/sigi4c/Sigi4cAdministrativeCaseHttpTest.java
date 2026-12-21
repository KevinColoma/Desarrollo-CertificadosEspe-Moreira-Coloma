package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

/** Tomcat/H2 propios: recorrido desde recepcion, aislamiento y recuperacion HTTP sin token del recibo. */
class Sigi4cAdministrativeCaseHttpTest {
    private ConfigurableApplicationContext context;
    private URI origin;
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final String BASE="/api/v1.0/private/administrative-cases";
    private long caseId;
    private String receiptKey;
    @BeforeEach void open() throws Exception {
        context=Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE},new MockEnvironment(),0);
        origin=URI.create("http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort());
        var director=login("director-demo"); receiptKey=UUID.randomUUID().toString();
        var request=HttpRequest.newBuilder(origin.resolve("/api/v1.0/private/reception/cases"))
                .header("X-XSRF-TOKEN",director.csrf()).header("Idempotency-Key",receiptKey)
                .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("""
                {"personId":7701,"sender":"external@example.test","subject":"Tres certificados",
                "summary":"Solicitud manual","receivedAt":"2026-01-01T09:00:00-05:00","participationIds":[8301,8302,8303]}
                """)).build();
        var created=director.client.send(request,HttpResponse.BodyHandlers.ofByteArray());
        assertThat(created.statusCode()).isEqualTo(201); caseId=JSON.readTree(created.body()).path("caseId").asLong();
    }
    @AfterEach void close() { if(context!=null) context.close(); }
    @Test void fullDirectorAssignmentAndAnalystStartSurviveNewHttpClientsAndKeepReceptionRestricted() throws Exception {
        var director=login("director-demo");
        var page=json(director.get(BASE)); assertThat(page.path("totalElements").asInt()).isEqualTo(2);
        var initial=json(director.get(BASE+"/"+caseId)); assertThat(initial.path("requests").size()).isEqualTo(3);
        assertThat(initial.path("requests").get(0).path("participationId").asLong()).isEqualTo(8301);
        var analysts=json(director.get(BASE+"/analysts")); assertThat(analysts.size()).isEqualTo(2);
        assertThat(analysts.get(0).path("personId").asLong()).isEqualTo(7603);
        var assigned=json(director.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7603}"));
        assertThat(assigned.path("caseInfo").path("state").asText()).isEqualTo("ASIGNADO");
        assertThat(assigned.path("caseInfo").path("assignerId").asLong()).isEqualTo(7602);
        assertThat(assigned.path("caseInfo").path("assignedAt").isTextual()).isTrue();
        assertThat(director.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7604}").statusCode()).isEqualTo(409);
        assertThat(json(director.get(BASE+"/"+caseId))).isEqualTo(assigned);
        var analyst=login("analista-uno");
        assertThat(json(analyst.get(BASE)).path("totalElements").asInt()).isEqualTo(1);
        assertThat(json(analyst.get(BASE+"/"+caseId))).isEqualTo(assigned);
        var started=json(analyst.post(BASE+"/"+caseId+"/start-attention","{}"));
        assertThat(started.path("caseInfo").path("state").asText()).isEqualTo("EN_REVISION");
        assertThat(started.path("caseInfo").path("startedAt").isTextual()).isTrue();
        assertThat(started.path("caseInfo").path("receivedAt")).isEqualTo(initial.path("caseInfo").path("receivedAt"));
        assertThat(started.path("requests")).isEqualTo(initial.path("requests"));
        assertThat(json(analyst.post(BASE+"/"+caseId+"/start-attention","{}"))).isEqualTo(started);
        assertThat(json(director.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7603}"))).isEqualTo(started);
        var fresh=login("analista-uno");
        assertThat(json(fresh.get(BASE+"/"+caseId))).isEqualTo(started);
        assertThat(json(fresh.get(BASE)).path("totalElements").asInt()).isEqualTo(1);
        assertThat(fresh.get(BASE+"/"+caseId).headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(login("analista-dos").get(BASE+"/"+caseId).statusCode()).isEqualTo(404);
        assertThat(director.get("/api/v1.0/private/reception/cases/"+caseId).statusCode()).isEqualTo(400);
        var ownReceipt=HttpRequest.newBuilder(origin.resolve("/api/v1.0/private/reception/cases/"+caseId))
                .header("Idempotency-Key",receiptKey).GET().build();
        assertThat(director.client.send(ownReceipt,HttpResponse.BodyHandlers.ofByteArray()).statusCode()).isEqualTo(200);
    }
    @Test void secondAnalystCannotSeeCountReadRequestsOrStartTheOtherAnalystsCase() throws Exception {
        login("director-demo").post(BASE+"/"+caseId+"/assignment","{\"analystId\":7603}");
        var other=login("analista-dos");
        var page=json(other.get(BASE)); assertThat(page.path("totalElements").asInt()).isZero();
        assertThat(page.path("content").size()).isZero();
        assertThat(other.get(BASE+"/"+caseId).statusCode()).isEqualTo(404);
        assertThat(other.post(BASE+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(404);
        assertThat(other.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7604}").statusCode()).isEqualTo(403);
        assertThat(other.get(BASE+"/analysts").statusCode()).isEqualTo(403);
        assertThat(other.get(BASE+"?analystId=7603").statusCode()).isEqualTo(400);
    }
    @ParameterizedTest @ValueSource(strings={"docente-carlos","director-fernando","analista-paula"})
    void unapprovedActorsHaveNoAdministrativeAccess(String alias) throws Exception {
        var actor=login(alias);
        assertThat(actor.get(BASE).statusCode()).isEqualTo(403);
        assertThat(actor.get(BASE+"/"+caseId).statusCode()).isEqualTo(403);
        assertThat(actor.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7603}").statusCode()).isEqualTo(403);
        assertThat(actor.post(BASE+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(403);
    }
    @Test void validatesCandidatesLiveAndRejectsAdministrativeFieldsAndIncompatibleCommands() throws Exception {
        var director=login("director-demo");
        for(String body:new String[]{"{\"analystId\":7303}","{\"analystId\":7701}","{\"analystId\":7603,\"assignerId\":7601}",
                "{\"analystId\":7603,\"assignedAt\":\"2020-01-01\"}","{\"analystId\":7603.5}","{\"analystId\":\"7603\"}"})
            assertThat(director.post(BASE+"/"+caseId+"/assignment",body).statusCode()).isEqualTo(400);
        new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner).update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7604");
        assertThat(json(director.get(BASE+"/analysts")).size()).isEqualTo(1);
        assertThat(director.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7604}").statusCode()).isEqualTo(400);
        assertThat(director.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7603}").statusCode()).isEqualTo(200);
        assertThat(director.post(BASE+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(403);
        assertThat(login("analista-uno").post(BASE+"/"+caseId+"/start-attention","{\"state\":\"EMITIDA\"}").statusCode()).isEqualTo(400);
        assertThat(director.get(BASE+"?size=101").statusCode()).isEqualTo(400);
    }
    @Test void requiresSessionAndCsrfForBothCommandsAndRevalidatesRole() throws Exception {
        assertThat(new Actor().get(BASE).statusCode()).isEqualTo(401);
        var director=login("director-demo");
        assertThat(director.send("POST",BASE+"/"+caseId+"/assignment","{\"analystId\":7603}",null).statusCode()).isEqualTo(403);
        assertThat(director.post(BASE+"/"+caseId+"/assignment","{\"analystId\":7603}").statusCode()).isEqualTo(200);
        var analyst=login("analista-uno");
        assertThat(analyst.send("POST",BASE+"/"+caseId+"/start-attention","{}","incorrecto").statusCode()).isEqualTo(403);
        new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner).update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7603");
        assertThat(analyst.get(BASE+"/"+caseId).statusCode()).isEqualTo(403);
        assertThat(analyst.post(BASE+"/"+caseId+"/start-attention","{}").statusCode()).isEqualTo(403);
    }
    private JsonNode json(HttpResponse<byte[]> response) throws Exception {
        assertThat(response.statusCode()).isEqualTo(200); return JSON.readTree(response.body());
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
        HttpResponse<byte[]> get(String path) throws Exception { return send("GET",path,null,null); }
        HttpResponse<byte[]> post(String path,String body) throws Exception { return send("POST",path,body,csrf()); }
        HttpResponse<byte[]> send(String method,String path,String body,String csrf) throws Exception {
            var builder=HttpRequest.newBuilder(origin.resolve(path)).timeout(Duration.ofSeconds(20));
            if(body!=null) builder.header("Content-Type","application/json");
            if(csrf!=null) builder.header("X-XSRF-TOKEN",csrf);
            return client.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
