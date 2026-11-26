/**
 * Archivo: MockSessionSecurityTest.java. Modulo: certificados.
 * Ejercita la cadena web del perfil mock con identidades simuladas en memoria.
 */
package ec.edu.espe.sigi.certificates.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.service.identity.IdentityQueryService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.sql.DataSource;
import java.util.List;
import java.util.Optional;

import static ec.edu.espe.sigi.certificates.security.MockSessionController.CSRF_PATH;
import static ec.edu.espe.sigi.certificates.security.MockSessionController.SESSION_PATH;
import static org.assertj.core.api.Assertions.assertThat;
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

@SpringBootTest(properties = {
        "APP_ENV=local",
        "app.auth.mock.aliases.fixture-one=101",
        "app.auth.mock.aliases.fixture-two=202",
        "app.cors.allowed-origins=http://localhost:4200"
})
@AutoConfigureMockMvc
@ActiveProfiles("mock")
class MockSessionSecurityTest {

    private static final String ME = "/api/v1.0/private/me";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";
    private static final String SESSION_COOKIE = "SIGI_MOCK_SESSION";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockBean
    private DataSource dataSource;

    @MockBean
    private IdentityQueryService identities;

    @Test
    void shouldRequireSessionForPrivateRequests() throws Exception {
        var request = mvc.perform(get(ME)).andExpect(status().isUnauthorized()).andReturn().getRequest();
        assertThat(request.getSession(false)).isNull();
        verifyNoInteractions(identities);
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
                .andExpect(jsonPath("$.permissions.length()").value(1))
                .andExpect(jsonPath("$.permissions[0]").value("VIEW_OWN_CONTEXT"))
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
