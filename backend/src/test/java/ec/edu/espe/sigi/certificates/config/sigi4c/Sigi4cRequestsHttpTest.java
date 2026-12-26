package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import ec.edu.espe.sigi.certificates.config.AuthModeGuard;
import ec.edu.espe.sigi.certificates.config.GlobalExceptionHandler;
import ec.edu.espe.sigi.certificates.config.MockSecurityConfig;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.controller.identity.MeController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestCommandController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestQueryController;
import ec.edu.espe.sigi.certificates.core.controller.research.ParticipationController;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapperImpl;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.MockSessionController;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.hibernate.dialect.H2Dialect;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static ec.edu.espe.sigi.certificates.config.MockSecurityConfig.CSRF_HEADER;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.CSRF_PATH;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.SESSION_PATH;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(Sigi4cRequestsHttpTest.SandboxConfiguration.class)
@ActiveProfiles("mock")
@TestPropertySource(properties = {
        "app.auth.mode=mock", "app.environment=local", "server.address=127.0.0.1",
        "server.forward-headers-strategy=none", "server.servlet.session.cookie.name=SIGI_6A_TEST",
        "spring.jackson.time-zone=America/Guayaquil",
        "sigi4c.test.http-sandbox.enabled=true",
        "app.auth.mock.aliases.one=7101", "app.auth.mock.aliases.two=7202",
        "app.auth.mock.aliases.analyst=7303", "app.auth.mock.aliases.missing=7999",
        "app.auth.mock.aliases.norole=7404", "app.auth.mock.aliases.unrecognized=7505"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class Sigi4cRequestsHttpTest {

    private static final String REQUESTS = ApiConstants.OWN_CERTIFICATE_REQUESTS;
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    @Autowired Sigi4cHttpStore store;
    @Autowired Sigi4cSyntheticCommandRepository repository;
    @Autowired InternalRequestMapper mapper;
    @Autowired Sigi4cPersonLookup people;
    @Autowired @Qualifier("portfolioStatements") List<String> portfolioStatements;
    private Sigi4cInternalRequestReadAdapter reads;
    private MockMvc mvc;

    @BeforeEach
    void configureHttp() {
        reads = new Sigi4cInternalRequestReadAdapter(store.read);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @Test
    void createsThenReadsAndReplaysTheSameRequestAcrossSeparateRoAndRegConnections() throws Exception {
        var actor = login("one");
        var created = register(actor, 8104).andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse();
        var body = json.readTree(created.getContentAsString());
        long id = body.path("requestId").asLong();
        assertThat(created.getHeader("Location")).isEqualTo(REQUESTS + "/" + id);
        assertThat(body.path("requestedAt").asText()).endsWith("-05:00");
        assertThat(body.path("status").asText()).isEqualTo("REGISTRADA");
        assertThat(body.path("certificate").isNull()).isTrue();
        register(login("one"), 8104).andExpect(status().isOk()).andExpect(content().json(body.toString(), true));
        mvc.perform(get(REQUESTS + "/" + id).session(actor.session()))
                .andExpect(status().isOk()).andExpect(content().json(body.toString(), true));
        mvc.perform(get(REQUESTS).session(actor.session()).param("participationId", "8104"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].requestId").value(id));
        assertThat(store.countPair(7101, 8104)).isEqualTo(1);
        assertThat(store.countPair(7202, 8104)).isZero();
    }

    @Test
    void listsAndCountsOnlyInternalRowsWithStablePagingAndOptionalCertificate() throws Exception {
        var actor = login("one");
        mvc.perform(get(REQUESTS).session(actor.session()).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].requestId").value(9102))
                .andExpect(jsonPath("$.items[0].certificate").isEmpty());
        mvc.perform(get(REQUESTS).session(actor.session()).param("size", "1").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].requestId").value(9101))
                .andExpect(jsonPath("$.items[0].certificate.identifier").value("SYNTHETIC-6A-CERT"));
        mvc.perform(get(REQUESTS + "/9101").session(actor.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedAt").value("2026-01-02T10:00:00.123456-05:00"));
        mvc.perform(get(REQUESTS).session(actor.session()).param("participationId", "8103"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void returnsTheSameNotFoundForForeignExternalAndUnknownDetails() throws Exception {
        var actor = login("one");
        var absent = mvc.perform(get(REQUESTS + "/9999").session(actor.session()))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        for (long id : List.of(9201L, 9103L)) {
            mvc.perform(get(REQUESTS + "/" + id).session(actor.session()))
                    .andExpect(status().isNotFound()).andExpect(content().string(absent));
        }
        var second = login("two");
        mvc.perform(get(REQUESTS).session(second.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.items[0].requestId").value(9201));
        mvc.perform(get(REQUESTS).session(actor.session()).param("participationId", "8201"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void keepsIssuedPriorAndConcealsExternalConflictMetadata() throws Exception {
        var actor = login("one");
        register(actor, 8101).andExpect(status().isOk()).andExpect(jsonPath("$.requestId").value(9101))
                .andExpect(jsonPath("$.status").value("EMITIDA"));
        register(actor, 8102).andExpect(status().isOk()).andExpect(jsonPath("$.requestId").value(9102))
                .andExpect(jsonPath("$.certificate").isEmpty());
        register(actor, 8103).andExpect(status().isConflict()).andExpect(content().json("""
                {"summary":"Conflicto","message":"Ya existe una solicitud por otra vía para esta participación.","errors":[]}
                """, true));
        assertThat(store.countPair(7101, 8103)).isEqualTo(1);
        verify(repository, never()).insertRegistered(anyLong(), anyLong());
    }

    @Test
    void rejectsForeignParticipationLikeAnUnknownOneAndKeepsActorsSeparate() throws Exception {
        var first = login("one");
        var unknown = register(first, 9999).andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        register(first, 8202).andExpect(status().isNotFound()).andExpect(content().string(unknown));
        register(login("two"), 8202).andExpect(status().isCreated());
        assertThat(store.countPair(7101, 8202)).isZero();
        assertThat(store.countPair(7202, 8202)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"personId", "ID_PERSONA", "ownerId"})
    void rejectsClientIdentityInBodyAndQueryWithoutChangingSessionOwner(String field) throws Exception {
        var actor = login("one");
        mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, csrf(actor.session()).token())
                        .contentType("application/json").content("{\"participationId\":8104,\"" + field + "\":7202}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(REQUESTS).session(actor.session()).param(field, "7202")).andExpect(status().isBadRequest());
        mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, csrf(actor.session()).token())
                        .param(field, "7202").contentType("application/json").content("{\"participationId\":8104}"))
                .andExpect(status().isBadRequest());
        assertThat(store.countPair(7101, 8104)).isZero();
        register(actor, 8104).andExpect(status().isCreated());
        assertThat(store.countPair(7202, 8104)).isZero();
    }

    @Test
    void deniesUnknownIdentityAnonymousAnalystAndInvalidCsrf() throws Exception {
        for (String alias : List.of("unknown", "missing")) {
            var form = csrf(null);
            mvc.perform(post(SESSION_PATH).session(form.session()).header(CSRF_HEADER, form.token())
                            .contentType("application/json").content("{\"alias\":\"" + alias + "\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(get(REQUESTS)).andExpect(status().isUnauthorized());
        mvc.perform(post(REQUESTS).contentType("application/json").content("{\"participationId\":8104}"))
                .andExpect(status().isUnauthorized());
        var analyst = login("analyst");
        mvc.perform(get(REQUESTS).session(analyst.session())).andExpect(status().isForbidden());
        register(analyst, 8104).andExpect(status().isForbidden());
        var teacher = login("one");
        mvc.perform(post(REQUESTS).session(teacher.session()).header(CSRF_HEADER, "invalid")
                        .contentType("application/json").content("{\"participationId\":8104}"))
                .andExpect(status().isForbidden());
        verify(repository, never()).insertRegistered(anyLong(), anyLong());
    }

    @Test
    void bindsTheServerCatalogToTheSameSyntheticPersonStoreWithoutHistoricalJpa() {
        assertThat(people.findPersonId(Sigi4cPersonLookup.Identifier.CEDULA, "SYNTHETIC-6A")).hasValue(7101);
        assertThat(people.findPersonId(Sigi4cPersonLookup.Identifier.ID_DOCENTE, "TEACHER-6B")).hasValue(7202);
        assertThat(context.getBeansOfType(EntityManagerFactory.class)).isEmpty();
        var portfolioAssembly = context.getBean(Sigi4cPortfolioReadAssembly.class);
        var portfolioFactory = portfolioAssembly.factory();
        assertThat(portfolioAssembly.transactionManager().getDataSource()).isSameAs(store.read);
        assertThat(portfolioFactory.getMetamodel().getEntities()).isEmpty();
        assertThat(context.getBeansOfType(ParticipationQueryRepository.class)).isEmpty();
        assertThat(context.getBeansOfType(IdentityQueryService.class)).isEmpty();
        assertThat(context.getBean(PersonIdentityReader.class).findById(7101).orElseThrow().firstNames())
                .isEqualTo("Carlos Alberto");
        assertThat(context.getBeansOfType(InternalRequestQueryRepository.class)).isEmpty();
        assertThat(context.getBeansOfType(Sigi4cDataSourceConfiguration.Pools.class)).isEmpty();
        assertThat(store.read).isNotSameAs(store.register);
        assertThat(new JdbcTemplate(store.owner).queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'TESIS_ESPE'
                """, Long.class)).isZero();
        // H2 comprueba solo su propia separacion de permisos, no los grants Oracle.
        assertThatThrownBy(() -> new JdbcTemplate(store.read).update(
                "DELETE FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(() -> new JdbcTemplate(store.register).queryForList(
                "SELECT * FROM SIGI4C_OWNER.PERSONA")).isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    @Test
    void completeTeacherJourneyDiscoversParticipationRegistersAndFindsTheSameRequest() throws Exception {
        var actor = login("one");
        mvc.perform(get("/api/v1.0/private/me").session(actor.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Carlos Alberto Andrade Vega"))
                .andExpect(jsonPath("$.roles[0]").value("DOCENTE"))
                .andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("CREATE_OWN_INTERNAL_REQUEST")));
        var portfolio = mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session())
                        .param("category", "LIBRO").param("size", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andReturn().getResponse();
        long participation = 0;
        for (var item : json.readTree(portfolio.getContentAsString()).path("items")) {
            if (item.path("participationId").asLong() == 8104) {
                participation = item.path("participationId").asLong();
            }
        }
        assertThat(participation).isEqualTo(8104);
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS + "/" + participation).session(actor.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category").value("LIBRO"))
                .andExpect(jsonPath("$.directProject").isEmpty())
                .andExpect(jsonPath("$.relatedProjects").isEmpty())
                .andExpect(jsonPath("$.functions[0].name").value("Autora"));
        var created = register(actor, participation).andExpect(status().isCreated()).andReturn().getResponse();
        long requestId = json.readTree(created.getContentAsString()).path("requestId").asLong();
        mvc.perform(get(REQUESTS).session(actor.session()).param("participationId", Long.toString(participation)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].requestId").value(requestId));
        mvc.perform(get(REQUESTS + "/" + requestId).session(actor.session())).andExpect(status().isOk())
                .andExpect(content().json(created.getContentAsString(), true));
        assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();
        assertThat(portfolioStatements).isNotEmpty().allSatisfy(sql ->
                assertThat(sql).contains("SIGI4C_OWNER.").doesNotContain("TESIS_ESPE."));
    }

    @Test
    void secondTeacherSeesOnlyOwnPortfolioAndCannotUseFirstTeachersResources() throws Exception {
        var first = login("one");
        var response = register(first, 8104).andExpect(status().isCreated()).andReturn().getResponse();
        long requestId = json.readTree(response.getContentAsString()).path("requestId").asLong();
        var second = login("two");
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(second.session())
                        .param("sort", "participationId,asc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].participationId").value(org.hamcrest.Matchers.contains(8201, 8202)));
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS + "/8104").session(second.session()))
                .andExpect(status().isNotFound());
        register(second, 8104).andExpect(status().isNotFound());
        mvc.perform(get(REQUESTS + "/" + requestId).session(second.session())).andExpect(status().isNotFound());
        assertThat(store.countPair(7202, 8104)).isZero();
    }

    @Test
    void portfolioSelectionPreservesIdempotencyAndCertificateContract() throws Exception {
        var actor = login("one");
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS + "/8101").session(actor.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.directProject.status").value("EN_EJECUCION"));
        var existing = register(actor, 8101).andExpect(status().isOk()).andReturn().getResponse();
        register(actor, 8101).andExpect(status().isOk()).andExpect(content().json(existing.getContentAsString(), true));
        mvc.perform(get(REQUESTS + "/9101").session(actor.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.certificate.certificateId").value(9501))
                .andExpect(jsonPath("$.certificate.identifier").value("SYNTHETIC-6A-CERT"))
                .andExpect(jsonPath("$.status").value("EMITIDA"));
        assertThat(store.countPair(7101, 8101)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROYECTO", "LIBRO", "PUBLICACION", "GRUPO", "RED"})
    void reusesExistingPortfolioQueriesAndMapperForEveryCategory(String category) throws Exception {
        var actor = login("one");
        var page = mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session())
                        .param("category", category).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].category").value(category)).andReturn().getResponse();
        long id = json.readTree(page.getContentAsString()).path("items").get(0).path("participationId").asLong();
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS + "/" + id).session(actor.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category").value(category));
        assertThat(portfolioStatements).allSatisfy(sql ->
                assertThat(sql).startsWith("SELECT ").contains("SIGI4C_OWNER.PARTICIPACION")
                        .doesNotContain("TESIS_ESPE."));
    }

    @Test
    void portfolioEnforcesSessionPermissionsAndRejectsClientOwnerOverrides() throws Exception {
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS)).andExpect(status().isUnauthorized());
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(login("analyst").session()))
                .andExpect(status().isForbidden());
        var actor = login("one");
        for (String key : List.of("personId", "ID_PERSONA", "ownerId")) {
            mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session()).param(key, "7202"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session()).header("X-Mock-User", "two"))
                .andExpect(status().isBadRequest());
        assertThat(portfolioStatements).isEmpty();
    }

    @Test
    void portfolioPagingAndRelatedProjectsPreserveTheExistingContract() throws Exception {
        var actor = login("one");
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session())
                        .param("size", "2").param("sort", "participationId,asc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(10))
                .andExpect(jsonPath("$.totalPages").value(5))
                .andExpect(jsonPath("$.items[*].participationId").value(org.hamcrest.Matchers.contains(8101, 8102)));
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session())
                        .param("size", "2").param("page", "1").param("sort", "participationId,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].participationId").value(org.hamcrest.Matchers.contains(8103, 8104)));
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS + "/8108").session(actor.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activity.categoryDetails.doi").value("SYNTHETIC-DOI"))
                .andExpect(jsonPath("$.relatedProjects[0].projectId").value(8801))
                .andExpect(jsonPath("$.relatedProjects[0].linkObservation").value("Enlace sintetico opcional"));
    }

    @Test
    void portfolioPersistenceFailureIsNotAnEmptySuccessAndDoesNotExposeSql() throws Exception {
        var actor = login("one");
        // Solo la base H2 desechable; identidad conserva permisos para revalidar la sesion.
        new JdbcTemplate(store.owner).execute("REVOKE SELECT ON SIGI4C_OWNER.PARTICIPACION FROM SYNTHETIC_RO");
        for (String path : List.of(ApiConstants.OWN_PARTICIPATIONS, ApiConstants.OWN_PARTICIPATIONS + "/8101")) {
            mvc.perform(get(path).session(actor.session()))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.summary").value("Error interno"))
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SIGI4C_OWNER"))))
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SELECT"))));
        }
        verify(repository, never()).insertRegistered(anyLong(), anyLong());
    }

    @Test
    void sandboxCannotBeComponentScannedAndRequiresExplicitActivation() {
        var metadata = AnnotationMetadata.introspect(SandboxConfiguration.class);
        assertThat(metadata.hasAnnotation("org.springframework.stereotype.Component")).isFalse();
        assertThat(metadata.hasMetaAnnotation("org.springframework.stereotype.Component")).isFalse();
        new WebApplicationContextRunner().withUserConfiguration(SandboxConfiguration.class).run(other -> {
            assertThat(other).hasNotFailed().doesNotHaveBean(Sigi4cHttpStore.class)
                    .doesNotHaveBean(ParticipationController.class).doesNotHaveBean(EntityManagerFactory.class);
        });
    }

    @Test
    void revalidatesCurrentSyntheticRolesBeforeUsingTheSameSession() throws Exception {
        var actor = login("one");
        new JdbcTemplate(store.owner).update(
                "UPDATE SIGI4C_OWNER.PERSONA_ROL SET id_rol = 2 WHERE id_persona = 7101");
        register(actor, 8108).andExpect(status().isForbidden());
        mvc.perform(get(REQUESTS).session(actor.session())).andExpect(status().isForbidden());
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1.0/private/me").session(actor.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.length()").value(1))
                .andExpect(jsonPath("$.permissions[0]").value("VIEW_OWN_CONTEXT"));
        assertThat(store.countPair(7101, 8108)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"norole", "unrecognized"})
    void validIdentityWithoutTeacherRoleNeverAcquiresBusinessPermissions(String alias) throws Exception {
        var actor = login(alias);
        mvc.perform(get("/api/v1.0/private/me").session(actor.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("norole".equals(alias)
                        ? "Marco Vinicio Villacís Torres" : "Fernando Javier Jácome Ruiz"))
                .andExpect(jsonPath("$.permissions.length()").value(1))
                .andExpect(jsonPath("$.permissions[0]").value("VIEW_OWN_CONTEXT"));
        mvc.perform(get(ApiConstants.OWN_PARTICIPATIONS).session(actor.session())).andExpect(status().isForbidden());
        mvc.perform(get(REQUESTS).session(actor.session())).andExpect(status().isForbidden());
        register(actor, 8104).andExpect(status().isForbidden());
        assertThat(store.countPair(7101, 8104)).isZero();
        verify(repository, never()).insertRegistered(anyLong(), anyLong());
    }

    @Test
    void identityJdbcFailureReturns503WithoutAuthenticatingOrExposingDetails() throws Exception {
        var actor = login("one");
        var form = csrf(null);
        // Solo H2: se prueba la falta de privilegio, no se cambia ningun grant Oracle.
        new JdbcTemplate(store.owner).execute("REVOKE SELECT ON SIGI4C_OWNER.ROL FROM SYNTHETIC_RO");
        mvc.perform(post(SESSION_PATH).session(form.session()).header(CSRF_HEADER, form.token())
                        .contentType("application/json").content("{\"alias\":\"one\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(content().string(""));
        mvc.perform(get("/api/v1.0/private/me").session(form.session())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1.0/private/me").session(actor.session()))
                .andExpect(status().isServiceUnavailable()).andExpect(content().string(""));
        register(actor, 8104).andExpect(status().isServiceUnavailable());
        verify(repository, never()).insertRegistered(anyLong(), anyLong());
    }

    @Test
    void inconsistentRecordedRoleFailsClosedOnTheNextRequest() throws Exception {
        var actor = login("one");
        // VARCHAR2 NOT NULL no impide espacios; no normalizar este dato a un rol autorizado.
        new JdbcTemplate(store.owner).update("UPDATE SIGI4C_OWNER.ROL SET nombre = ' ' WHERE id_rol = 1");
        mvc.perform(get("/api/v1.0/private/me").session(actor.session()))
                .andExpect(status().isServiceUnavailable()).andExpect(content().string(""));
        register(actor, 8104).andExpect(status().isServiceUnavailable());
        assertThat(store.countPair(7101, 8104)).isZero();
    }

    @Test
    void rollsBackAnInsertBeforeReturning503AndKeepsItOutOfRo() throws Exception {
        doAnswer(invocation -> {
            invocation.callRealMethod();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void beforeCommit(boolean readOnly) {
                    throw new DataAccessResourceFailureException("Synthetic pre-commit failure");
                }
            });
            return null;
        }).when(repository).insertRegistered(7101, 8105);
        register(login("one"), 8105).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("No se pudo confirmar la solicitud."));
        assertThat(store.countPair(7101, 8105)).isZero();
        assertThat(reads.count(7101, 8105L)).isZero();
    }

    @Test
    void doesNotRecoverAnUnrelatedUniqueViolationAsIdempotency() throws Exception {
        new JdbcTemplate(store.owner).execute("""
                ALTER TABLE SIGI4C_OWNER.SOLICITUD_CERTIFICADO ADD COLUMN synthetic_slot INT
                    GENERATED ALWAYS AS (CASE WHEN id_participacion IN (8101, 8106) THEN 1 ELSE NULL END)
                """);
        new JdbcTemplate(store.owner).execute("""
                CREATE UNIQUE INDEX SIGI4C_OWNER.UQ_SYNTHETIC_OTHER
                ON SIGI4C_OWNER.SOLICITUD_CERTIFICADO (synthetic_slot)
                """);
        register(login("one"), 8106).andExpect(status().isInternalServerError());
        assertThat(store.countPair(7101, 8106)).isZero();
    }

    @Test
    void reportsReadInfrastructureFailureWithoutAnEmptySuccessOrSqlDetails() throws Exception {
        doThrow(new DataAccessResourceFailureException("synthetic SQL must not be exposed"))
                .when(mapper).toResponse(any(InternalRequestRow.class));
        mvc.perform(get(REQUESTS).session(login("one").session())).andExpect(status().isServiceUnavailable())
                .andExpect(content().json("""
                {"summary":"Servicio no disponible","message":"No se pudieron consultar las solicitudes.","errors":[]}
                """, true));
    }

    @Test
    void reconcilesTheUniquePairRaceOnlyAfterRollbackOnANewRegTransaction() throws Exception {
        var barrier = new CyclicBarrier(2);
        var writeBindings = new ConcurrentHashMap<Thread, Object>();
        var rolledBack = ConcurrentHashMap.<Thread>newKeySet();
        var recovered = new AtomicInteger();
        doAnswer(invocation -> {
            var result = (Optional<?>) invocation.callRealMethod();
            var thread = Thread.currentThread();
            var binding = TransactionSynchronizationManager.getResource(store.register);
            assertThat(binding).isNotNull();
            assertThat(TransactionSynchronizationManager.hasResource(store.read)).isFalse();
            if (result.isEmpty()) {
                writeBindings.put(thread, binding);
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            rolledBack.add(thread);
                        }
                    }
                });
                barrier.await(10, TimeUnit.SECONDS);
            } else if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
                assertThat(rolledBack).contains(thread);
                assertThat(binding).isNotSameAs(writeBindings.get(thread));
                recovered.incrementAndGet();
            }
            return result;
        }).when(repository).findPrior(7101, 8107);
        var first = login("one");
        var second = login("one");
        var workers = Executors.newFixedThreadPool(2);
        try {
            var a = workers.submit(() -> register(first, 8107).andReturn().getResponse());
            var b = workers.submit(() -> register(second, 8107).andReturn().getResponse());
            var responseA = a.get(15, TimeUnit.SECONDS);
            var responseB = b.get(15, TimeUnit.SECONDS);
            assertThat(List.of(responseA.getStatus(), responseB.getStatus())).containsExactlyInAnyOrder(201, 200);
            assertThat(json.readTree(responseA.getContentAsString())).isEqualTo(json.readTree(responseB.getContentAsString()));
            assertThat(store.countPair(7101, 8107)).isEqualTo(1);
            verify(repository, times(2)).insertRegistered(7101, 8107);
            assertThat(rolledBack).hasSize(1);
            assertThat(recovered).hasValue(1);
        } finally {
            workers.shutdownNow();
        }
    }

    private ResultActions register(Session actor, long participationId) throws Exception {
        return mvc.perform(post(REQUESTS).session(actor.session()).header(CSRF_HEADER, csrf(actor.session()).token())
                .contentType("application/json").content("{\"participationId\":" + participationId + "}"));
    }

    private Session login(String alias) throws Exception {
        var form = csrf(null);
        var session = mvc.perform(post(SESSION_PATH).session(form.session()).header(CSRF_HEADER, form.token())
                        .contentType("application/json").content("{\"alias\":\"" + alias + "\"}"))
                .andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
        return csrf((MockHttpSession) session);
    }

    private Session csrf(MockHttpSession session) throws Exception {
        var request = get(CSRF_PATH);
        if (session != null) {
            request.session(session);
        }
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        return new Session((MockHttpSession) result.getRequest().getSession(false),
                json.readTree(result.getResponse().getContentAsString()).path("token").asText());
    }

    private record Session(MockHttpSession session, String token) {}

    /** Solo src/test y activacion explicita; no define un segundo contrato REST. */
    // Configuracion "lite": sin @Configuration/@Component para no entrar en el escaneo del host.
    // SpringJUnitWebConfig la registra explicitamente; la bandera sigue siendo obligatoria.
    @ConditionalOnProperty(name = "sigi4c.test.http-sandbox.enabled", havingValue = "true")
    @EnableWebMvc
    @Import({AuthModeGuard.class, MockSecurityConfig.class, MockSessionController.class,
            MeController.class, OwnResourceAccess.class, GlobalExceptionHandler.class,
            InternalRequestQueryController.class, ParticipationController.class, ParticipationRowMapper.class})
    static class SandboxConfiguration {
        @Bean(destroyMethod = "close") Sigi4cHttpStore store() throws Exception { return new Sigi4cHttpStore(); }
        @Bean ObjectMapper json() {
            return new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        }
        @Bean WebMvcConfigurer jsonConverters(ObjectMapper json) {
            return new WebMvcConfigurer() {
                @Override public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
                    converters.stream().filter(MappingJackson2HttpMessageConverter.class::isInstance)
                            .map(MappingJackson2HttpMessageConverter.class::cast).forEach(c -> c.setObjectMapper(json));
                }
            };
        }
        @Bean PersonIdentityReader identities(Sigi4cHttpStore store) {
            return new Sigi4cIdentityReadAssembly(store.read).reader();
        }
        @Bean MockIdentityService mockIdentityService(MockIdentityCatalog catalog, PersonIdentityReader identities) {
            return new MockIdentityService(catalog, identities);
        }
        @Bean Sigi4cPersonLookup people(Sigi4cHttpStore store) { return new Sigi4cPersonLookup(store.read); }
        @Bean InternalRequestMapper mapper() {
            return spy(new InternalRequestMapperImpl());
        }
        @Bean List<String> portfolioStatements() { return new CopyOnWriteArrayList<>(); }
        @Bean(destroyMethod = "close") Sigi4cPortfolioReadAssembly portfolioAssembly(Sigi4cHttpStore store,
                OwnResourceAccess access, ParticipationRowMapper mapper,
                @Qualifier("portfolioStatements") List<String> statements) {
            return new Sigi4cPortfolioReadAssembly(store.read, access, mapper, H2Dialect.class, sql -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
                assertThat(TransactionSynchronizationManager.hasResource(store.read)).isTrue();
                assertThat(TransactionSynchronizationManager.hasResource(store.register)).isFalse();
                assertThat(sql).startsWith("SELECT ").contains("SIGI4C_OWNER.").doesNotContain("TESIS_ESPE.");
                statements.add(sql);
                return sql;
            });
        }
        @Bean ParticipationQueryService portfolioService(Sigi4cPortfolioReadAssembly assembly) {
            return assembly.service();
        }
        @Bean InternalRequestQueryService queryService(Sigi4cHttpStore store,
                OwnResourceAccess access, InternalRequestMapper mapper) {
            return new Sigi4cReadAssembly(store.read, access, mapper).service();
        }
        @Bean Sigi4cSyntheticCommandRepository commands(Sigi4cHttpStore store) {
            return spy(new Sigi4cSyntheticCommandRepository(store.register));
        }
        @Bean InternalRequestCommandService commandService(Sigi4cSyntheticCommandRepository repository,
                OwnResourceAccess access, InternalRequestMapper mapper, Sigi4cHttpStore store) {
            return new InternalRequestCommandService(repository, access, mapper, new JdbcTransactionManager(store.register));
        }
        @Bean InternalRequestCommandController commandController(InternalRequestCommandService service, ObjectMapper json) {
            return new InternalRequestCommandController(service, json);
        }
    }
}
