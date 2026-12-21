package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import java.net.*;
import java.net.http.*;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class Sigi4cReceptionHttpTest {
    private ConfigurableApplicationContext context;
    private URI origin;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String BASE = "/api/v1.0/private/reception";
    private static final String SESSION = "/api/v1.0/dev/mock/session";
    private static final String BODY = """
            {"personId":7701,"sender":"exdocente@example.test","subject":"Pedido",
            "summary":"Tres participaciones","receivedAt":"2026-01-01T09:00:00-05:00",
            "participationIds":[8301,8302,8303]}
            """;
    @BeforeEach void open() {
        context = Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE}, new MockEnvironment(), 0);
        origin = URI.create("http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort());
    }
    @AfterEach void close() { context.close(); }
    @Test void registersAndReadsOnlyTheReceiptWithItsKeyAndReplaysWithoutDuplicates() throws Exception {
        var actor = login("director-demo"); var key = UUID.randomUUID().toString();
        var applicant = actor.send("GET", BASE+"/applicant?identification=SYNTHETIC-EXT-1", null, null, null);
        assertThat(applicant.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(applicant.body()).path("participations").size()).isEqualTo(3);
        var first = actor.send("POST", BASE+"/cases", BODY, actor.csrf(), key);
        assertThat(first.statusCode()).isEqualTo(201);
        var detail = JSON.readTree(first.body());
        assertThat(detail.path("state").asText()).isEqualTo("RECIBIDO");
        assertThat(detail.path("requests").size()).isEqualTo(3);
        String path = BASE+"/cases/"+detail.path("caseId").asLong();
        var read = actor.send("GET", path, null, null, key);
        assertThat(read.statusCode()).isEqualTo(200); assertThat(JSON.readTree(read.body())).isEqualTo(detail);
        assertThat(read.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(actor.send("POST", BASE+"/cases", BODY, actor.csrf(), key).statusCode()).isEqualTo(200);
        assertThat(actor.send("GET", path, null, null, UUID.randomUUID().toString()).statusCode()).isEqualTo(404);
        assertThat(actor.send("GET", BASE+"/cases/9601", null, null, key).statusCode()).isEqualTo(404);
        assertThat(actor.send("GET", path, null, null, null).statusCode()).isEqualTo(400);
        assertThat(actor.send("GET", BASE+"/cases", null, null, key).statusCode()).isIn(401,403);
        assertThat(actor.send("POST", BASE+"/cases", BODY, actor.csrf(), UUID.randomUUID().toString()).statusCode()).isEqualTo(409);
        assertThat(new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner)
                .queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO", Long.class)).isEqualTo(2);
        var other = login("analista-uno");
        assertThat(other.send("GET", path, null, null, key).statusCode()).isEqualTo(403);
        assertThat(other.send("POST", BASE+"/cases", BODY, other.csrf(), key).statusCode()).isEqualTo(403);
    }
    @ParameterizedTest @ValueSource(strings = {"docente-carlos","analista-uno","analista-dos","director-fernando"})
    void deniesActorsWithoutReceptionPermission(String alias) throws Exception {
        var actor = login(alias); var key = UUID.randomUUID().toString();
        assertThat(actor.send("GET", BASE+"/applicant?identification=SYNTHETIC-EXT-1", null,null,key).statusCode()).isEqualTo(403);
        assertThat(actor.send("POST", BASE+"/cases",BODY,actor.csrf(),key).statusCode()).isEqualTo(403);
        assertThat(actor.send("GET",BASE+"/cases/9601",null,null,key).statusCode()).isEqualTo(403);
    }
    @Test void requiresSessionAndCsrfAndRejectsCallerSuppliedAdministrativeFields() throws Exception {
        var anonymous = new Actor(); var key = UUID.randomUUID().toString();
        assertThat(anonymous.send("POST",BASE+"/cases",BODY,anonymous.csrf(),key).statusCode()).isEqualTo(401);
        var actor = login("director-demo");
        assertThat(actor.send("POST",BASE+"/cases",BODY,null,key).statusCode()).isEqualTo(403);
        assertThat(actor.send("POST",BASE+"/cases",BODY,"incorrecto",key).statusCode()).isEqualTo(403);
        for (String field : new String[]{"actorId","caseId","state","roles","permissions"}) {
            String forged = BODY.trim().replaceFirst("\\{", "{\""+field+"\":\"ADMIN\",");
            assertThat(actor.send("POST",BASE+"/cases",forged,actor.csrf(),key).statusCode()).isEqualTo(400);
        }
        assertThat(actor.send("POST",BASE+"/cases",BODY.replace("7701","7101"),actor.csrf(),key).statusCode()).isEqualTo(400);
        assertThat(actor.send("POST",BASE+"/cases",BODY.replace("8303","8104"),actor.csrf(),key).statusCode()).isEqualTo(409);
        assertThat(actor.send("POST",BASE+"/cases",BODY,actor.csrf(),"bad-key").statusCode()).isEqualTo(400);
        for (String invalid : new String[]{"null", BODY.replace("7701", "7701.5"),
                BODY.replace("8301", "\"8301\""), BODY.replace("Tres participaciones", " "),
                BODY.replace("2026-01-01", "2099-01-01")}) {
            assertThat(actor.send("POST",BASE+"/cases",invalid,actor.csrf(),key).statusCode()).isEqualTo(400);
        }
    }
    @Test void revalidatesDirectorRoleOnExistingSession() throws Exception {
        var actor = login("director-demo");
        new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner)
                .update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7602");
        assertThat(actor.send("POST",BASE+"/cases",BODY,actor.csrf(),UUID.randomUUID().toString()).statusCode()).isEqualTo(403);
    }
    @Test void directorRegistersListsAndAssignsInOneSessionThenAnalystStartsAttention() throws Exception {
        var director = login("director-demo");
        var key = UUID.randomUUID().toString();
        var created = director.send("POST", BASE+"/cases", BODY, director.csrf(), key);
        assertThat(created.statusCode()).isEqualTo(201);
        var receipt = JSON.readTree(created.body());
        assertThat(receipt.path("requests").size()).isEqualTo(3);
        assertThat(receipt.path("requests").findValuesAsText("state")).containsOnly("REGISTRADA");
        long caseId = receipt.path("caseId").asLong();
        var jdbc = new JdbcTemplate(context.getBean(Sigi4cHttpStore.class).owner);
        assertThat(jdbc.queryForObject("SELECT actor_id FROM SIGI4C_OWNER.DEMO_RECEPCION_REGISTRO WHERE id_caso=?",
                Long.class, caseId)).isEqualTo(7602);
        var roles = new java.util.ArrayList<String>();
        JSON.readTree(director.send("GET", "/api/v1.0/private/me", null, null, null).body())
                .path("roles").forEach(role -> roles.add(role.asText()));
        assertThat(roles).containsExactly("DIRECTOR_INVESTIGACION");
        String cases = "/api/v1.0/private/administrative-cases";
        var list = director.send("GET", cases, null, null, null);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(list.body()).path("content").findValuesAsText("caseId")).contains(Long.toString(caseId));
        var detail = director.send("GET", cases+"/"+caseId, null, null, null);
        assertThat(detail.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(detail.body()).path("requests").size()).isEqualTo(3);
        var assigned = director.send("POST", cases+"/"+caseId+"/assignment", "{\"analystId\":7603}", director.csrf(), null);
        assertThat(assigned.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(assigned.body()).path("caseInfo").path("state").asText()).isEqualTo("ASIGNADO");
        assertThat(JSON.readTree(assigned.body()).path("caseInfo").path("assignerId").asLong()).isEqualTo(7602);
        var analyst = login("analista-uno");
        var started = analyst.send("POST", cases+"/"+caseId+"/start-attention", "{}", analyst.csrf(), null);
        assertThat(started.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(started.body()).path("caseInfo").path("state").asText()).isEqualTo("EN_REVISION");
    }
    private Actor login(String alias) throws Exception {
        var actor = new Actor();
        assertThat(actor.send("POST",SESSION,"{\"alias\":\""+alias+"\"}",actor.csrf(),null).statusCode()).isEqualTo(204);
        return actor;
    }
    private class Actor {
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
                .connectTimeout(java.time.Duration.ofSeconds(5)).build();
        String csrf() throws Exception { return JSON.readTree(send("GET","/api/v1.0/dev/mock/csrf",null,null,null).body()).path("token").asText(); }
        HttpResponse<byte[]> send(String method,String path,String body,String csrf,String key) throws Exception {
            var request = HttpRequest.newBuilder(origin.resolve(path)).timeout(java.time.Duration.ofSeconds(20));
            if(csrf!=null) request.header("X-XSRF-TOKEN",csrf);
            if(key!=null) request.header("Idempotency-Key",key);
            if(body!=null) request.header("Content-Type","application/json");
            return client.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
