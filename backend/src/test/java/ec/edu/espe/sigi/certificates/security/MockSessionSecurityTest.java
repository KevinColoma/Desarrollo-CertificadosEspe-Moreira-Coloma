/**
 * Archivo: MockSessionSecurityTest.java. Modulo: certificados.
 * Ejercita la cadena web del perfil mock con identidades simuladas en memoria.
 */
package ec.edu.espe.sigi.certificates.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.Activity;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.BookDetails;
import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationStatus;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationRows;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestQueryRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static ec.edu.espe.sigi.certificates.security.MockSessionController.CSRF_PATH;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.SESSION_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "APP_ENV=local",
        "app.auth.mock.aliases.analista-paula=202",
        "app.auth.mock.aliases.fixture-one=101",
        "app.auth.mock.aliases.fixture-two=202",
        "app.cors.allowed-origins=http://localhost:4200"
})
@AutoConfigureMockMvc
@ActiveProfiles("mock")
class MockSessionSecurityTest {

    private static final String ME = "/api/v1.0/private/me";
    private static final String PARTICIPATIONS = ApiConstants.OWN_PARTICIPATIONS;
    private static final String INTERNAL_REQUESTS = ApiConstants.OWN_CERTIFICATE_REQUESTS;
    private static final String PORTFOLIO_PAGE = PARTICIPATIONS + "?page=0&size=5";
    private static final ParticipationSearch DEFAULT_SEARCH = new ParticipationSearch(null, null, 0, 20,
            ParticipationSearch.SortField.START_DATE, ParticipationSearch.Direction.DESC);
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";
    private static final String SESSION_COOKIE = "SIGI_MOCK_SESSION";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @LocalServerPort
    private int port;

    @MockBean
    private DataSource dataSource;

    @MockBean
    private IdentityQueryService identities;

    @MockBean
    private ParticipationQueryRepository participations;

    @MockBean
    private InternalRequestQueryRepository internalRequests;

    @MockBean
    private PlatformTransactionManager transactionManager;

    @Test
    void shouldRequireSessionForPrivateRequests() throws Exception {
        var request = mvc.perform(get(ME)).andExpect(status().isUnauthorized()).andReturn().getRequest();
        assertThat(request.getSession(false)).isNull();
        verifyNoInteractions(identities);
    }

    @Test
    void shouldNotExposeReceptionOutsideH2(
            @Autowired org.springframework.context.ApplicationContext context) throws Exception {
        assertThat(context.getBeansOfType(
                ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService.class)).isEmpty();
        assertThat(context.getBeansOfType(
                ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseService.class)).isEmpty();
        assertThat(context.getBeansOfType(
                ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewService.class)).isEmpty();
        assertThat(context.getBeansOfType(
                ec.edu.espe.sigi.certificates.core.service.administration.ExternalCertificatePdfService.class)).isEmpty();
        assertThat(context.getBeansOfType(
                ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeFollowupService.class)).isEmpty();
        var mapping = context.getBean("requestMappingHandlerMapping",
                org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class);
        assertThat(mapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPatternValues().stream()))
                .noneMatch(path -> path.startsWith("/api/v1.0/private/reception")
                        || path.startsWith("/api/v1.0/private/administrative-cases"));
        mvc.perform(get("/api/v1.0/private/reception/applicant")
                .param("identification", "SYNTHETIC-EXT-1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1.0/private/administrative-cases")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectUnknownAliasWithoutCreatingAnAuthenticatedSession() throws Exception {
        var form = csrf(null);
        login(form, "{\"alias\":\"unapproved\"}").andExpect(status().isUnauthorized());
        mvc.perform(get(ME).session(form.session())).andExpect(status().isUnauthorized());
        verifyNoInteractions(identities);
    }

    @Test
    void shouldRejectAnAllowedAliasWithoutAnExistingPerson() throws Exception {
        when(identities.findById(101L)).thenReturn(Optional.empty());
        var form = csrf(null);
        login(form, "{\"alias\":\"fixture-one\"}").andExpect(status().isUnauthorized());
        mvc.perform(get(ME).session(form.session())).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRotateSessionAndKeepRolesSeparateFromPermissions() throws Exception {
        stubPerson(101, "Primera", List.of("DOCENTE", "SOLICITANTE", "ROL_DESCONOCIDO"));
        var form = csrf(null);
        String previousId = form.session().getId();
        var session = signIn(form, "fixture-one");

        assertThat(form.session().isInvalid()).isTrue();
        assertThat(session.getId()).isNotEqualTo(previousId);
        mvc.perform(get(ME).session(session).param("personId", "202"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("fixture-one"))
                .andExpect(jsonPath("$.displayName").value("Primera Ficticia"))
                .andExpect(jsonPath("$.roles[0]").value("DOCENTE"))
                .andExpect(jsonPath("$.roles[1]").value("SOLICITANTE"))
                .andExpect(jsonPath("$.roles[2]").value("ROL_DESCONOCIDO"))
                .andExpect(jsonPath("$.permissions.length()").value(3))
                .andExpect(jsonPath("$.permissions[0]").value("VIEW_OWN_CONTEXT"))
                .andExpect(jsonPath("$.permissions[1]").value("VIEW_OWN_PARTICIPATIONS"))
                .andExpect(jsonPath("$.permissions[2]").value("VIEW_OWN_INTERNAL_REQUESTS"))
                .andExpect(jsonPath("$.personId").doesNotExist())
                .andExpect(jsonPath("$.identification").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());
        mvc.perform(get("/api/v1.0/private/certificates").session(session)).andExpect(status().isForbidden());
        assertRejectedSession(previousId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"X-Mock-Role", "X-Mock-User"})
    void shouldRejectLegacyHeadersWithAndWithoutSession(String headerName) throws Exception {
        mvc.perform(get(ME).header(headerName, "ADMIN")).andExpect(status().isBadRequest());

        stubPerson(101, "Primera", List.of());
        var session = signIn(csrf(null), "fixture-one");
        mvc.perform(get(ME).session(session).header(headerName, "ADMIN")).andExpect(status().isBadRequest());
        mvc.perform(get(ME).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").isEmpty())
                .andExpect(jsonPath("$.permissions.length()").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"personId\":202", "\"role\":\"ADMIN\"", "\"permissions\":[\"ADMIN\"]"})
    void shouldRejectAdditionalIdentityOrPermissionFields(String field) throws Exception {
        login(csrf(null), "{\"alias\":\"fixture-one\"," + field + "}")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(identities);
    }

    @Test
    void shouldReplaceTheIdentityAndInvalidateTheOldSession() throws Exception {
        stubPerson(101, "Primera", List.of("ANALISTA"));
        stubPerson(202, "Segunda", List.of("DIRECTOR_INVESTIGACION"));
        var oldSession = signIn(csrf(null), "fixture-one");
        String oldId = oldSession.getId();
        var newSession = signIn(csrf(oldSession), "fixture-two");

        assertThat(oldSession.isInvalid()).isTrue();
        assertThat(newSession.getId()).isNotEqualTo(oldId);
        assertRejectedSession(oldId);
        mvc.perform(get(ME).session(newSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("fixture-two"))
                .andExpect(jsonPath("$.roles[0]").value("DIRECTOR_INVESTIGACION"));
    }

    @Test
    void shouldRequireCsrfForLoginAndLogoutAndRejectOldTokenAfterRotation() throws Exception {
        var form = csrf(null);
        mvc.perform(post(SESSION_PATH).session(form.session())
                        .contentType("application/json").content("{\"alias\":\"fixture-one\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(identities);

        stubPerson(101, "Primera", List.of());
        var session = signIn(form, "fixture-one");
        mvc.perform(delete(SESSION_PATH).session(session)).andExpect(status().isForbidden());
        mvc.perform(delete(SESSION_PATH).session(session).header(CSRF_HEADER, form.token()))
                .andExpect(status().isForbidden());
        var freshForm = csrf(session);
        mvc.perform(delete(SESSION_PATH).session(session).header(CSRF_HEADER, freshForm.token()))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(SESSION_COOKIE, 0));
        assertThat(session.isInvalid()).isTrue();
        assertRejectedSession(session.getId());
    }

    @Test
    void shouldRejectExpiredSessionIdentifier() throws Exception {
        stubPerson(101, "Primera", List.of());
        var session = signIn(csrf(null), "fixture-one");
        String expiredId = session.getId();
        session.invalidate(); // Simula que el contenedor retiro la sesion al vencer.
        assertRejectedSession(expiredId);
    }

    @Test
    void shouldRevalidateRolesAndInvalidateSessionWhenPersonIsRemoved() throws Exception {
        stubPerson(101, "Primera", List.of("ANALISTA"));
        var session = signIn(csrf(null), "fixture-one");
        mvc.perform(get(ME).session(session)).andExpect(jsonPath("$.roles[0]").value("ANALISTA"));

        stubPerson(101, "Primera", List.of());
        mvc.perform(get(ME).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").isEmpty())
                .andExpect(jsonPath("$.permissions.length()").value(1));

        when(identities.findById(101L)).thenReturn(Optional.empty());
        mvc.perform(get(ME).session(session)).andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void shouldFailClosedWhenOracleIsUnavailable() throws Exception {
        stubPerson(101, "Primera", List.of("ANALISTA"));
        var session = signIn(csrf(null), "fixture-one");
        when(identities.findById(101L)).thenThrow(new DataAccessResourceFailureException("Fixture unavailable"));
        mvc.perform(get(ME).session(session))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(""));

        var form = csrf(null);
        login(form, "{\"alias\":\"fixture-one\"}").andExpect(status().isServiceUnavailable());
        mvc.perform(get(ME).session(form.session())).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectRemoteConnectionsAndUntrustedHostsAndOrigins() throws Exception {
        mvc.perform(get(CSRF_PATH).header("X-Forwarded-For", "127.0.0.1").with(request -> {
            request.setRemoteAddr("192.0.2.10");
            return request;
        })).andExpect(status().isForbidden());
        mvc.perform(get(CSRF_PATH).with(request -> {
            request.setServerName("example.invalid");
            return request;
        })).andExpect(status().isForbidden());
        mvc.perform(get(CSRF_PATH).header("Origin", "http://example.invalid")).andExpect(status().isForbidden());
        verifyNoInteractions(identities);
    }

    @Test
    void shouldRequireASessionForListAndDetail() throws Exception {
        mvc.perform(get(PARTICIPATIONS)).andExpect(status().isUnauthorized());
        mvc.perform(get(PARTICIPATIONS + "/42")).andExpect(status().isUnauthorized());
        verifyNoInteractions(identities, participations);
    }

    @Test
    void shouldReturnForbiddenForAnAnalystWhoseSessionCanReadOwnContext() throws Exception {
        stubPerson(202, "Paula", List.of("ANALISTA"));
        var session = signIn(csrf(null), "analista-paula");

        mvc.perform(get(ME).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("analista-paula"))
                .andExpect(jsonPath("$.roles[0]").value("ANALISTA"))
                .andExpect(jsonPath("$.permissions.length()").value(1))
                .andExpect(jsonPath("$.permissions[0]").value("VIEW_OWN_CONTEXT"));
        mvc.perform(get(PORTFOLIO_PAGE).session(session)).andExpect(status().isForbidden())
                .andExpect(content().string(""))
                .andExpect(result -> assertThat(result.getResponse().getErrorMessage()).isNull());
        verifyNoInteractions(participations);
    }

    @Test
    void shouldPreserveForbiddenStatusThroughTheServletContainer() throws Exception {
        stubPerson(202, "Paula", List.of("ANALISTA"));
        URI server = URI.create("http://127.0.0.1:" + port);
        var client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(5)).version(HttpClient.Version.HTTP_1_1).build();

        var csrfResponse = client.send(HttpRequest.newBuilder(server.resolve(CSRF_PATH)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(csrfResponse.statusCode()).isEqualTo(200);
        String token = json.readTree(csrfResponse.body()).path("token").asText();
        var loginResponse = client.send(HttpRequest.newBuilder(server.resolve(SESSION_PATH))
                        .header(CSRF_HEADER, token).header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"alias\":\"analista-paula\"}")).build(),
                HttpResponse.BodyHandlers.discarding());
        assertThat(loginResponse.statusCode()).isEqualTo(204);

        var contextResponse = client.send(HttpRequest.newBuilder(server.resolve(ME)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(contextResponse.statusCode()).isEqualTo(200);
        assertThat(json.readTree(contextResponse.body()).path("permissions").toString())
                .isEqualTo("[\"VIEW_OWN_CONTEXT\"]");

        for (String path : List.of(PORTFOLIO_PAGE, INTERNAL_REQUESTS, INTERNAL_REQUESTS + "/81")) {
            var forbidden = client.send(HttpRequest.newBuilder(server.resolve(path)).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(forbidden.statusCode()).as(path).isEqualTo(403);
            assertThat(forbidden.body()).isEmpty();
        }
        verifyNoInteractions(participations, internalRequests);
    }

    @Test
    void shouldDenyAnAnalystOrDirectorWithoutTheTeacherRoleEvenIfARecordedRoleMatchesThePermission() throws Exception {
        stubPerson(202, "Segunda", List.of("ANALISTA", "DIRECTOR_INVESTIGACION", "VIEW_OWN_PARTICIPATIONS"));
        var session = signIn(csrf(null), "fixture-two");
        mvc.perform(get(PARTICIPATIONS).session(session)).andExpect(status().isForbidden());
        mvc.perform(get(PARTICIPATIONS + "/42").session(session)).andExpect(status().isForbidden());
        verifyNoInteractions(participations);
    }

    @Test
    void shouldListTeacherRowsWithAcceptedFiltersAndReturnAStablePageContract() throws Exception {
        var session = teacherSession();
        var search = new ParticipationSearch(ParticipationCategory.PROYECTO, ParticipationStatus.ANULADA, 1, 1,
                ParticipationSearch.SortField.NAME, ParticipationSearch.Direction.ASC);
        var row = new ParticipationRows.Summary(42L, "PROYECTO", "Proyecto",
                "ANULADA", LocalDateTime.of(2025, 4, 1, 9, 52, 17), null, "DADO_DE_BAJA");
        when(participations.findPage(101L, search)).thenReturn(List.of(row));
        when(participations.count(101L, search)).thenReturn(2L);
        when(participations.findFunctions(101L, List.of(42L))).thenReturn(List.of(
                new ParticipationRows.Function(42, "Autor", null),
                new ParticipationRows.Function(42, "Editor", "Descripción")));

        mvc.perform(get(PARTICIPATIONS).session(session).param("category", "PROYECTO")
                        .param("participationStatus", "ANULADA").param("page", "1").param("size", "1")
                        .param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].participationId").value(42))
                .andExpect(jsonPath("$.items[0].personId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.items[0].participationStatus").value("ANULADA"))
                .andExpect(jsonPath("$.items[0].directProjectStatus").value("DADO_DE_BAJA"))
                .andExpect(jsonPath("$.items[0].startDate").value("2025-04-01T09:52:17"))
                .andExpect(jsonPath("$.items[0].endDate").hasJsonPath())
                .andExpect(jsonPath("$.items[0].functions.length()").value(2));
        verify(participations).findPage(101L, search);
        verify(participations).count(101L, search);
        verify(participations).findFunctions(101L, List.of(42L));
        verifyNoMoreInteractions(participations);
    }

    @Test
    void shouldReturnEmptyPageWithoutReadingFunctions() throws Exception {
        mvc.perform(get(PARTICIPATIONS).session(teacherSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
        verify(participations).findPage(101L, DEFAULT_SEARCH);
        verify(participations).count(101L, DEFAULT_SEARCH);
        verifyNoMoreInteractions(participations);
    }

    @Test
    void shouldReturnTheSameNotFoundForAnotherTeachersParticipationAndAnUnknownId() throws Exception {
        stubPerson(202, "Segunda", List.of("DOCENTE"));
        var owner = signIn(csrf(null), "fixture-two");
        var otherTeacher = teacherSession();
        var row = new ParticipationRows.Summary(42L, "LIBRO", "Libro", "REGISTRADA", null, null, null);
        when(participations.findDetail(202L, 42L)).thenReturn(Optional.of(
                new ParticipationRows.Detail(row, null, null, new Activity(61L, "Libro", null,
                        new BookDetails(71L, null, null, null, null, null)))));
        mvc.perform(get(PARTICIPATIONS + "/42").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("LIBRO"))
                .andExpect(jsonPath("$.activity.categoryDetails.bookId").value(71))
                .andExpect(jsonPath("$.activity.categoryDetails.isbn").hasJsonPath())
                .andExpect(jsonPath("$.activity.categoryDetails.isbn").doesNotExist())
                .andExpect(jsonPath("$.relatedProjects").isEmpty());

        String foreign = mvc.perform(get(PARTICIPATIONS + "/42").session(otherTeacher))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        mvc.perform(get(PARTICIPATIONS + "/43").session(otherTeacher))
                .andExpect(status().isNotFound()).andExpect(content().string(foreign));
        verify(participations).findDetail(202L, 42L);
        verify(participations).findFunctions(202L, List.of(42L));
        verify(participations).findRelatedProjects(202L, 42L);
        verify(participations).findDetail(101L, 42L);
        verify(participations).findDetail(101L, 43L);
        verifyNoMoreInteractions(participations);
    }

    @Test
    void shouldApplyRoleChangesOnTheNextRequestWithoutReissuingTheSession() throws Exception {
        var session = teacherSession();
        mvc.perform(get(PARTICIPATIONS).session(session)).andExpect(status().isOk());
        stubPerson(101, "Primera", List.of("SOLICITANTE"));
        mvc.perform(get(PARTICIPATIONS).session(session)).andExpect(status().isForbidden());
        mvc.perform(get(ME).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.length()").value(1));
    }

    @ParameterizedTest
    @CsvSource({
            "category,PROYECTOS", "category,libro", "participationStatus,ACTIVA", "size,101", "size,0",
            "page,-1", "page,2147483648", "sort,'startDate,asc,desc'", "sort,'name,up'",
            "sort,'personId,asc'", "sort,''", "personId,202", "ID_PERSONA,202", "alias,fixture-two", "role,DOCENTE"
    })
    void shouldRejectInvalidListParameters(String parameter, String value) throws Exception {
        mvc.perform(get(PARTICIPATIONS).session(teacherSession()).param(parameter, value))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(participations);
    }

    @Test
    void shouldRejectDuplicateParametersAndAnyDetailQueryParameter() throws Exception {
        var session = teacherSession();
        mvc.perform(get(PARTICIPATIONS).session(session).param("category", "LIBRO", "LIBRO"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(PARTICIPATIONS + "/42").session(session).param("personId", "202"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(participations);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "+2", "1.2", "99999999999999", "x"})
    void shouldRejectInvalidParticipationIds(String id) throws Exception {
        mvc.perform(get(PARTICIPATIONS + "/" + id).session(teacherSession())).andExpect(status().isBadRequest());
        verifyNoInteractions(participations);
    }

    @Test
    void shouldReportUnavailableDataWithoutReturningAnEmptyPageOrSqlDetails() throws Exception {
        var session = teacherSession();
        when(participations.findPage(101L, DEFAULT_SEARCH))
                .thenThrow(new DataAccessResourceFailureException("Fixture SQL failure"));
        mvc.perform(get(PARTICIPATIONS).session(session)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("No se pudo consultar el portafolio."));
    }

    @Test
    void shouldRequireSessionForInternalRequestListAndDetail() throws Exception {
        mvc.perform(get(INTERNAL_REQUESTS)).andExpect(status().isUnauthorized());
        mvc.perform(get(INTERNAL_REQUESTS + "/81")).andExpect(status().isUnauthorized());
        verifyNoInteractions(identities, internalRequests);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ANALISTA", "DIRECTOR_INVESTIGACION", "VIEW_OWN_INTERNAL_REQUESTS"})
    void shouldDenyInternalRequestsWithoutTheTeacherRole(String role) throws Exception {
        stubPerson(101, "Primera", List.of(role));
        var session = signIn(csrf(null), "fixture-one");
        mvc.perform(get(INTERNAL_REQUESTS).session(session)).andExpect(status().isForbidden());
        mvc.perform(get(INTERNAL_REQUESTS + "/81").session(session)).andExpect(status().isForbidden());
        verifyNoInteractions(internalRequests);
    }

    @Test
    void shouldRemoveInternalRequestPermissionWhenTeacherRoleIsRevoked() throws Exception {
        var session = teacherSession();
        mvc.perform(get(INTERNAL_REQUESTS).session(session)).andExpect(status().isOk());
        stubPerson(101, "Primera", List.of("SOLICITANTE"));
        mvc.perform(get(INTERNAL_REQUESTS).session(session)).andExpect(status().isForbidden());
        mvc.perform(get(INTERNAL_REQUESTS + "/81").session(session)).andExpect(status().isForbidden());
        mvc.perform(get(ME).session(session)).andExpect(status().isOk())
                .andExpect(content().json("{\"permissions\":[\"VIEW_OWN_CONTEXT\"]}"));
    }

    @Test
    void shouldListFilteredInternalRequestsAndExposeOnlyCertificateMetadata() throws Exception {
        var session = teacherSession();
        var search = new InternalRequestSearch(42L, 0, 1);
        var requestedAt = LocalDateTime.parse("2025-02-10T12:34:56.123456");
        var issuedAt = requestedAt.plusDays(1);
        var row = new InternalRequestRow(81, 42, "EMITIDA", requestedAt,
                new InternalRequestRow.CertificateSummary(91, "SYNTHETIC-91", issuedAt));
        when(internalRequests.findPage(101, search)).thenReturn(List.of(row));
        when(internalRequests.count(101, search)).thenReturn(1L);
        when(internalRequests.findDetail(101, 81)).thenReturn(Optional.of(row));

        String item = """
                {"requestId":81,"participationId":42,"status":"EMITIDA","requestedAt":"2025-02-10T12:34:56.123456-05:00",
                 "certificate":{"certificateId":91,"identifier":"SYNTHETIC-91","issuedAt":"2025-02-11T12:34:56.123456-05:00"}}
                """;
        mvc.perform(get(INTERNAL_REQUESTS).session(session).param("participationId", "42").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        {"items":[%s],"page":0,"size":1,"totalElements":1,"totalPages":1}
                        """.formatted(item), true));
        mvc.perform(get(INTERNAL_REQUESTS + "/81").session(session))
                .andExpect(status().isOk()).andExpect(content().json(item, true));
        verify(internalRequests).findPage(101, search);
        verify(internalRequests).count(101, search);
        verify(internalRequests).findDetail(101, 81);
        verifyNoMoreInteractions(internalRequests);
    }

    @Test
    void shouldFilterIssuedRequestsWithoutChangingPermissions() throws Exception {
        var session = teacherSession();
        var search = new InternalRequestSearch(null, 0, 1, true);
        var requestedAt = LocalDateTime.parse("2025-02-10T12:34:56");
        var row = new InternalRequestRow(81, 42, "EMITIDA", requestedAt,
                new InternalRequestRow.CertificateSummary(91, "SYNTHETIC-91", requestedAt));
        when(internalRequests.findPage(101, search)).thenReturn(List.of(row));
        when(internalRequests.count(101, search)).thenReturn(1L);
        mvc.perform(get(INTERNAL_REQUESTS).session(session).param("issuedOnly", "true").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].status").value("EMITIDA"))
                .andExpect(jsonPath("$.items[0].certificate.identifier").value("SYNTHETIC-91"));
        mvc.perform(get(ME).session(session)).andExpect(status().isOk())
                .andExpect(content().json("{\"permissions\":[\"VIEW_OWN_CONTEXT\",\"VIEW_OWN_PARTICIPATIONS\",\"VIEW_OWN_INTERNAL_REQUESTS\"]}"));
        verify(internalRequests).findPage(101, search);
        verify(internalRequests).count(101, search);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRUE", "1", "yes", "", "EMITIDA", "false OR 1=1"})
    void shouldRejectInvalidIssuedOnlyParameters(String value) throws Exception {
        mvc.perform(get(INTERNAL_REQUESTS).session(teacherSession()).param("issuedOnly", value))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(internalRequests);
    }

    @Test
    void shouldRejectDuplicateIssuedOnlyAndKeepDetailParameterFree() throws Exception {
        var session = teacherSession();
        mvc.perform(get(INTERNAL_REQUESTS).session(session).param("issuedOnly", "true", "false"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(INTERNAL_REQUESTS + "/81").session(session).param("issuedOnly", "true"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(internalRequests);
    }
    @Test
    void shouldReturnAnEmptyPageAndPreserveTheNullCertificateInDetail() throws Exception {
        var session = teacherSession();
        var requestedAt = LocalDateTime.parse("2025-02-10T12:34:56");
        when(internalRequests.findDetail(101, 82))
                .thenReturn(Optional.of(new InternalRequestRow(82, 43, "OBSERVADA", requestedAt, null)));

        mvc.perform(get(INTERNAL_REQUESTS).session(session)).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
                        """, true));
        mvc.perform(get(INTERNAL_REQUESTS + "/82").session(session)).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"requestId":82,"participationId":43,"status":"OBSERVADA",
                         "requestedAt":"2025-02-10T12:34:56-05:00","certificate":null}
                        """, true));
    }

    @Test
    void shouldReturnTheSameInternalRequestNotFoundForAnyInaccessibleId() throws Exception {
        var session = teacherSession();
        String notFound = mvc.perform(get(INTERNAL_REQUESTS + "/83").session(session))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        for (long requestId : List.of(84L, 85L)) {
            mvc.perform(get(INTERNAL_REQUESTS + "/" + requestId).session(session))
                    .andExpect(status().isNotFound()).andExpect(content().string(notFound));
        }
        for (long requestId : List.of(83L, 84L, 85L)) {
            verify(internalRequests).findDetail(101, requestId);
        }
    }

    @ParameterizedTest
    @CsvSource({"participationId,0", "participationId,10000000000", "participationId,1.2",
            "size,101", "page,-1", "page,2147483648", "personId,202", "idCaso,1", "sort,'requestedAt,asc'"})
    void shouldRejectInvalidInternalRequestListParameters(String parameter, String value) throws Exception {
        mvc.perform(get(INTERNAL_REQUESTS).session(teacherSession()).param(parameter, value))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(internalRequests);
    }

    @Test
    void shouldRejectRepeatedFiltersAndInvalidDetailParameters() throws Exception {
        var session = teacherSession();
        mvc.perform(get(INTERNAL_REQUESTS).session(session).param("participationId", "42", "43"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(INTERNAL_REQUESTS + "/81").session(session).param("personId", "202"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(INTERNAL_REQUESTS + "/10000000000").session(session))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(internalRequests);
    }

    @Test
    void shouldRejectPostEvenWithTheCurrentCsrfToken() throws Exception {
        var session = teacherSession();
        var form = csrf(session);
        mvc.perform(post(INTERNAL_REQUESTS).session(session).header(CSRF_HEADER, form.token())
                        .header("X-Internal-Request-Sandbox", "true")
                        .contentType("application/json").content("{\"participationId\":42}"))
                .andExpect(status().isForbidden());
        mvc.perform(get(ME).session(session).header("X-Internal-Request-Sandbox", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.permissions.length()").value(3));
        verifyNoInteractions(internalRequests);
    }

    @Test
    void shouldReportUnavailableIdentityOrRequestData() throws Exception {
        var session = teacherSession();
        when(internalRequests.findPage(101, new InternalRequestSearch(null, 0, 20)))
                .thenThrow(new DataAccessResourceFailureException("Fixture SQL failure"));
        mvc.perform(get(INTERNAL_REQUESTS).session(session)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("No se pudieron consultar las solicitudes."));

        when(identities.findById(101L)).thenThrow(new DataAccessResourceFailureException("Fixture unavailable"));
        mvc.perform(get(INTERNAL_REQUESTS + "/81").session(session))
                .andExpect(status().isServiceUnavailable()).andExpect(content().string(""));
    }

    private MockHttpSession teacherSession() throws Exception {
        stubPerson(101, "Primera", List.of("DOCENTE", "SOLICITANTE"));
        return signIn(csrf(null), "fixture-one");
    }

    private Form csrf(MockHttpSession session) throws Exception {
        var request = get(CSRF_PATH);
        if (session != null) {
            request.session(session);
        }
        var result = mvc.perform(request).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        String token = json.readTree(result.getResponse().getContentAsString()).path("token").asText();
        assertThat(token).isNotBlank();
        return new Form((MockHttpSession) result.getRequest().getSession(false), token);
    }

    private MockHttpSession signIn(Form form, String alias) throws Exception {
        return (MockHttpSession) login(form, "{\"alias\":\"" + alias + "\"}")
                .andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
    }

    private ResultActions login(Form form, String body) throws Exception {
        return mvc.perform(post(SESSION_PATH).session(form.session()).header(CSRF_HEADER, form.token())
                .contentType("application/json").content(body));
    }

    private void assertRejectedSession(String sessionId) throws Exception {
        mvc.perform(get(ME).cookie(new Cookie(SESSION_COOKIE, sessionId))).andExpect(status().isUnauthorized());
    }

    private void stubPerson(long id, String name, List<String> roles) {
        when(identities.findById(id)).thenReturn(Optional.of(new PersonIdentityDTO(id, name, "Ficticia", roles)));
    }

    private record Form(MockHttpSession session, String token) {
    }
}
