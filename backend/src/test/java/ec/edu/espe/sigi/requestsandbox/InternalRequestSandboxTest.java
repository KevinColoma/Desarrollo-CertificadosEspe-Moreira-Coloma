/**
 * Archivo: InternalRequestSandboxTest.java. Modulo: certificados.
 * Verifica el contrato HTTP y las transacciones reales sobre H2 sintetico.
 */
package ec.edu.espe.sigi.requestsandbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.CertificatesApplication;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static ec.edu.espe.sigi.certificates.config.MockSecurityConfig.CSRF_HEADER;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.CSRF_PATH;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.SESSION_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = {CertificatesApplication.class, InternalRequestSandbox.Configuration.class}, properties = {
        "APP_ENV=local",
        "app.auth.mock.aliases.fixture-one=101",
        "app.auth.mock.aliases.fixture-two=202",
        "app.auth.mock.aliases.fixture-analyst=303"
})
@AutoConfigureMockMvc
@ActiveProfiles("mock")
class InternalRequestSandboxTest {

    private static final String REQUESTS = ApiConstants.OWN_CERTIFICATE_REQUESTS;
    private static final String ME = "/api/v1.0/private/me";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired EmbeddedDatabase database;
    @SpyBean InternalRequestCommandRepository repository;

    @Test
    void shouldCreateOneInternalRequestAndRecoverTheSameResultAfterAResponseIsLost() throws Exception {
        var actor = login("fixture-one");
        mvc.perform(get(ME).session(actor.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions[3]").value("CREATE_OWN_INTERNAL_REQUEST"));
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS + "/41").session(actor.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.directProject.status").value("EN_EJECUCION"));

        var initial = register(actor, 41).andExpect(status().isCreated()).andReturn().getResponse();
        var created = json.readTree(initial.getContentAsString());
        long id = created.path("requestId").asLong();
        assertThat(initial.getHeader("Location")).isEqualTo(REQUESTS + "/" + id);
        assertThat(created.path("status").asText()).isEqualTo("REGISTRADA");
        assertThat(created.path("certificate").isNull()).isTrue();
        assertThat(created.path("requestedAt").asText()).endsWith("-05:00");

        // Otro intento del mismo actor, como si el cliente no hubiese recibido el 201.
        register(login("fixture-one"), 41).andExpect(status().isOk())
                .andExpect(content().json(created.toString(), true));
        mvc.perform(get(REQUESTS + "/" + id).session(actor.session()))
                .andExpect(status().isOk()).andExpect(content().json(created.toString(), true));
        mvc.perform(get(REQUESTS).session(actor.session()).param("participationId", "41"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        assertThat(countPair(101, 41)).isEqualTo(1);
        assertThat(jdbc().queryForObject("SELECT id_caso FROM TESIS_ESPE.SOLICITUD_CERTIFICADO WHERE id_solicitud = ?",
                Long.class, id)).isNull();
        assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(1);
        assertThat(count("REVISION_ADMINISTRATIVA")).isZero();
        assertThat(count("CERTIFICADO")).isEqualTo(1);
    }

    @Test
    void shouldRegisterDistinctParticipationsAndIsolateTheSecondTeacher() throws Exception {
        var first = login("fixture-one");
        register(first, 42).andExpect(status().isCreated()).andExpect(jsonPath("$.participationId").value(42));
        register(first, 45).andExpect(status().isCreated()).andExpect(jsonPath("$.participationId").value(45));
        var second = login("fixture-two");
        register(second, 52).andExpect(status().isCreated()).andExpect(jsonPath("$.participationId").value(52));
        assertThat(countPair(101, 42)).isEqualTo(1);
        assertThat(countPair(101, 45)).isEqualTo(1);
        assertThat(countPair(202, 52)).isEqualTo(1);
        mvc.perform(get(REQUESTS).session(second.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].participationId").value(52));
    }

    @Test
    void shouldReturnTheSameNotFoundForForeignAndMissingParticipations() throws Exception {
        var actor = login("fixture-two");
        String foreign = register(actor, 42).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        register(actor, 99).andExpect(status().isNotFound()).andExpect(content().string(foreign));
        assertThat(countPair(202, 42)).isZero();
    }

    @Test
    void shouldKeepTheIssuedHistoryAndReportExternalConflictsWithoutExposingTheCase() throws Exception {
        var actor = login("fixture-one");
        register(actor, 43).andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value(81)).andExpect(jsonPath("$.status").value("EMITIDA"))
                .andExpect(jsonPath("$.requestedAt").value("2025-02-11T10:00:00.123456-05:00"))
                .andExpect(jsonPath("$.certificate.identifier").value("SANDBOX-CERT-91"));
        register(actor, 44).andExpect(status().isConflict())
                .andExpect(content().json("""
                        {"summary":"Conflicto","message":"Ya existe una solicitud por otra vía para esta participación.","errors":[]}
                        """, true));
        assertThat(countPair(101, 43)).isEqualTo(1);
        assertThat(countPair(101, 44)).isEqualTo(1);
    }

    @Test
    void shouldRollBackTheInsertBeforeReturningAnInfrastructureFailure() throws Exception {
        doAnswer(invocation -> {
            invocation.callRealMethod();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void beforeCommit(boolean readOnly) {
                    throw new DataAccessResourceFailureException("Synthetic failure before commit");
                }
            });
            return null;
        }).when(repository).insertRegistered(101, 46);

        var actor = login("fixture-one");
        register(actor, 46).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("No se pudo confirmar la solicitud."));
        assertThat(countPair(101, 46)).isZero();
    }

    @Test
    void shouldNotTreatAnUnrelatedDatabaseConstraintAsAReplay() throws Exception {
        jdbc().execute("""
                ALTER TABLE TESIS_ESPE.SOLICITUD_CERTIFICADO ADD COLUMN test_slot NUMBER(1,0)
                    GENERATED ALWAYS AS (CASE WHEN id_participacion IN (43, 49) THEN 1 END)
                """);
        jdbc().execute("CREATE UNIQUE INDEX TESIS_ESPE.UQ_TEST_SLOT ON TESIS_ESPE.SOLICITUD_CERTIFICADO (test_slot)");
        try {
            register(login("fixture-one"), 49).andExpect(status().isInternalServerError());
            assertThat(countPair(101, 49)).isZero();
        } finally {
            jdbc().execute("DROP INDEX TESIS_ESPE.UQ_TEST_SLOT");
            jdbc().execute("ALTER TABLE TESIS_ESPE.SOLICITUD_CERTIFICADO DROP COLUMN test_slot");
        }
    }

    @Test
    void shouldRecoverTheConcurrentLoserInANewTransactionAfterRollback() throws Exception {
        var firstLookup = new CyclicBarrier(2);
        var writeBindings = new ConcurrentHashMap<Thread, Object>();
        var rolledBack = ConcurrentHashMap.<Thread>newKeySet();
        var recoveryReads = new AtomicInteger();
        doAnswer(invocation -> {
            var result = (Optional<?>) invocation.callRealMethod();
            var thread = Thread.currentThread();
            var binding = TransactionSynchronizationManager.getResource(database);
            assertThat(binding).isNotNull();
            if (result.isEmpty()) {
                writeBindings.put(thread, binding);
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            rolledBack.add(thread);
                        }
                    }
                });
                firstLookup.await(10, TimeUnit.SECONDS);
            } else if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
                assertThat(binding).isNotSameAs(writeBindings.get(thread));
                assertThat(rolledBack).contains(thread);
                recoveryReads.incrementAndGet();
            }
            return result;
        }).when(repository).findPrior(101, 47);

        var first = login("fixture-one");
        var second = login("fixture-one");
        var workers = Executors.newFixedThreadPool(2);
        try {
            var a = workers.submit(() -> register(first, 47).andReturn().getResponse());
            var b = workers.submit(() -> register(second, 47).andReturn().getResponse());
            var responseA = a.get(15, TimeUnit.SECONDS);
            var responseB = b.get(15, TimeUnit.SECONDS);
            assertThat(List.of(responseA.getStatus(), responseB.getStatus())).containsExactlyInAnyOrder(201, 200);
            assertThat(json.readTree(responseA.getContentAsString())).isEqualTo(json.readTree(responseB.getContentAsString()));
            assertThat(countPair(101, 47)).isEqualTo(1);
            assertThat(recoveryReads).hasValue(1);
            assertThat(rolledBack).hasSize(1);
        } finally {
            workers.shutdownNow();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "[]", "{\"participationId\":\"48\"}", "{\"participationId\":48.0}",
            "{\"participationId\":0}", "{\"participationId\":10000000000}", "{\"participationId\":48,\"participationId\":48}",
            "{\"participationId\":48,\"personId\":101}", "{\"participationId\":48,\"state\":\"EMITIDA\"}",
            "{\"participationId\":48,\"idCaso\":null}", "{\"participationId\":48,\"signer\":1}", "{\"participationId\":48} {}"})
    void shouldRejectInvalidOrUnexpectedBodyFields(String body) throws Exception {
        write(login("fixture-one"), body, status().isBadRequest());
        assertThat(countPair(101, 48)).isZero();
    }

    @Test
    void shouldRejectUnsupportedBodyTypeAndQueryParameters() throws Exception {
        var actor = login("fixture-one");
        mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, actor.token())
                        .contentType("text/plain").content("{\"participationId\":48}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, csrf(actor.session()).token())
                        .param("via", "internal")
                        .contentType("application/json").content("{\"participationId\":48}"))
                .andExpect(status().isBadRequest());
        assertThat(countPair(101, 48)).isZero();
    }

    @Test
    void shouldRejectAbsentSessionInvalidCsrfAndInsufficientPermission() throws Exception {
        mvc.perform(post(REQUESTS).contentType("application/json").content("{\"participationId\":48}"))
                .andExpect(status().isUnauthorized());
        var actor = login("fixture-one");
        mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, "invalid")
                        .contentType("application/json").content("{\"participationId\":48}"))
                .andExpect(status().isForbidden());
        register(login("fixture-analyst"), 48).andExpect(status().isForbidden());
        assertThat(countPair(101, 48)).isZero();
    }

    @Test
    void shouldRecheckTeacherRoleOnTheSameSessionBeforeExposingOrUsingThePermission() throws Exception {
        var actor = login("fixture-one");
        jdbc().update("UPDATE TESIS_ESPE.PERSONA_ROL SET id_rol = 2 WHERE id_persona = 101");
        try {
            register(actor, 48).andExpect(status().isForbidden());
            mvc.perform(get(ME).session(actor.session())).andExpect(status().isOk())
                    .andExpect(content().json("{\"permissions\":[\"VIEW_OWN_CONTEXT\"]}"));
            assertThat(countPair(101, 48)).isZero();
        } finally {
            jdbc().update("UPDATE TESIS_ESPE.PERSONA_ROL SET id_rol = 1 WHERE id_persona = 101");
        }
    }

    private ResultActions register(Session actor, long participationId) throws Exception {
        return mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, csrf(actor.session()).token())
                .contentType("application/json").content("{\"participationId\":" + participationId + "}"));
    }

    private void write(Session actor, String body, ResultMatcher expected) throws Exception {
        mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, actor.token())
                .contentType("application/json").content(body)).andExpect(expected);
    }

    private Session login(String alias) throws Exception {
        var form = csrf(null);
        var newSession = mvc.perform(post(SESSION_PATH).session(form.session()).header(CSRF_HEADER, form.token())
                        .contentType("application/json").content("{\"alias\":\"" + alias + "\"}"))
                .andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
        return csrf((MockHttpSession) newSession);
    }

    private Session csrf(MockHttpSession existing) throws Exception {
        var request = get(CSRF_PATH);
        if (existing != null) {
            request.session(existing);
        }
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        var token = json.readTree(result.getResponse().getContentAsString()).path("token").asText();
        return new Session((MockHttpSession) result.getRequest().getSession(false), token);
    }

    private JdbcTemplate jdbc() {
        return new JdbcTemplate(database);
    }

    private long countPair(long ownerId, long participationId) {
        return jdbc().queryForObject("""
                SELECT COUNT(*) FROM TESIS_ESPE.SOLICITUD_CERTIFICADO WHERE id_persona = ? AND id_participacion = ?
                """, Long.class, ownerId, participationId);
    }

    private long count(String table) {
        return jdbc().queryForObject("SELECT COUNT(*) FROM TESIS_ESPE." + table, Long.class);
    }

    private record Session(MockHttpSession session, String token) {
    }
}
