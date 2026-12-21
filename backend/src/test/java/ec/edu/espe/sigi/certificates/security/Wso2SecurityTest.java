package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.config.Wso2SecurityConfig;
import ec.edu.espe.sigi.certificates.core.controller.identity.MeController;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.boot.autoconfigure.security.oauth2.resource.OAuth2ResourceServerProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthentication;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import javax.sql.DataSource;
import org.mockito.ArgumentCaptor;

import static ec.edu.espe.sigi.certificates.security.Wso2HttpFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class Wso2SecurityTest {

    private static final String ME = ApiConstants.API_V1 + ApiConstants.PRIVATE + "/me";
    private final Wso2HttpFixture http = new Wso2HttpFixture();
    private final DataSource unusedOracle = mock(DataSource.class);
    private final MeController me = spy(new MeController());

    @Test
    void keepsMeContractAndTypedPrincipalThroughRealOpaqueAuthentication() {
        http.introspection(ACTIVE);
        http.get(USERINFO, """
                {"sub":"subject-one","name":"User visual","email":"visual@example.invalid",
                 "USER_ID":"VISUAL-01","CEDULA":"000123","roles":["ADMIN"],"unknown":"discarded"}
                """);
        http.get(PERSONAL, """
                {"sub":"subject-one","name":"Personal visual","CORREO_PERSONAL":"personal@example.invalid",
                 "TIPO":"Visual type","UBICACION":"Visual location","GRADO":"Visual degree",
                 "ESCALAFON":"Visual scale","NACIONALIDAD":"Visual nationality","SEXO":"Visual gender",
                 "URLFOTO":"https://images.example.invalid/photo","groups":["DIRECTOR"]}
                """);
        run(mvc -> {
            var result = mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(14))
                    .andExpect(jsonPath("$.username").value("subject-one"))
                    .andExpect(jsonPath("$.displayName").value("Personal visual"))
                    .andExpect(jsonPath("$.email").value("visual@example.invalid"))
                    .andExpect(jsonPath("$.institutionalId").value("VISUAL-01"))
                    .andExpect(jsonPath("$.identification").value("000123"))
                    .andExpect(jsonPath("$.personalEmail").value("personal@example.invalid"))
                    .andExpect(jsonPath("$.personType").value("Visual type"))
                    .andExpect(jsonPath("$.location").value("Visual location"))
                    .andExpect(jsonPath("$.degree").value("Visual degree"))
                    .andExpect(jsonPath("$.escalafon").value("Visual scale"))
                    .andExpect(jsonPath("$.nationality").value("Visual nationality"))
                    .andExpect(jsonPath("$.gender").value("Visual gender"))
                    .andExpect(jsonPath("$.photoUrl").value("https://images.example.invalid/photo"))
                    .andExpect(jsonPath("$.roles[0]").value("READER"))
                    .andExpect(jsonPath("$.roles.length()").value(1))
                    .andExpect(jsonPath("$.unknown").doesNotExist()).andReturn();
            var captured = ArgumentCaptor.forClass(Authentication.class);
            verify(me).me(captured.capture());
            var authentication = (BearerTokenAuthentication) captured.getValue();
            assertThat(authentication.getPrincipal()).isInstanceOf(Wso2AuthenticatedPrincipal.class);
            assertThat(authentication.getTokenAttributes()).doesNotContainKeys("CEDULA", "USER_ID", "name");
            assertThat(result.getRequest().getSession(false)).isNull();
        });
    }

    @Test
    void missingSubKeepsOriginalUsernameAndDoesNotAdoptComplementaryLogin() {
        http.introspection("{\"active\":true,\"client_id\":\"frontend\",\"username\":\"original\"}");
        http.get(USERINFO, "{\"username\":\"attacker\",\"preferred_username\":\"attacker\",\"name\":\"Visual\"}");
        http.get(PERSONAL, "{}");
        run(mvc -> mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("original"))
                .andExpect(jsonPath("$.displayName").value("Visual")));
    }

    @Test
    void preservesScalarVisualIdentifiersAndDoesNotExposeAnInventedUsernameWithoutSub() {
        http.introspection("{\"active\":true,\"client_id\":\"frontend\"}");
        http.get(USERINFO, "{\"USER_ID\":123,\"name\":\"Visual\"}");
        http.get(PERSONAL, "{\"CEDULA\":\"000123\",\"username\":\"not-authenticated\"}");
        run(mvc -> mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").isEmpty())
                .andExpect(jsonPath("$.institutionalId").value("123"))
                .andExpect(jsonPath("$.identification").value("000123"))
                .andExpect(jsonPath("$.displayName").value("Visual")));
    }

    @Test
    void subjectMismatchReturnsUnauthorizedThroughSpringWithoutEchoingSubjects() {
        http.introspection(ACTIVE);
        http.get(USERINFO, "{\"sub\":\"different-subject\"}");
        run(mvc -> mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("different-subject")))));
    }

    @Test
    void inactiveTokenReturnsUnauthorized() {
        http.introspection("{\"active\":false}");
        run(mvc -> mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isUnauthorized()));
    }

    @Test
    void authenticatedTokenDoesNotPublishRequestPost() {
        http.introspection(ACTIVE);
        http.get(USERINFO, "{}");
        http.get(PERSONAL, "{}");
        run(mvc -> mvc.perform(post(ApiConstants.OWN_CERTIFICATE_REQUESTS)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType("application/json").content("{\"participationId\":1}"))
                .andExpect(status().isNotFound()));
    }

    private void run(HttpAssertions assertions) {
        new WebApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("wso2"))
                .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class,
                        JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class))
                .withUserConfiguration(Wso2SecurityConfig.class)
                .withBean(MeController.class, () -> me)
                .withBean(RestTemplateBuilder.class, () -> http.builder)
                .withBean(OAuth2ResourceServerProperties.class, () -> http.properties)
                .withBean(DataSource.class, () -> unusedOracle)
                .withPropertyValues("app.validate.clientid=true", "app.frontend.clientid=frontend",
                        "app.userinfo-url=" + USERINFO, "app.personal-info-url=" + PERSONAL)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var mappings = context.getBean(RequestMappingHandlerMapping.class).getHandlerMethods();
                    assertThat(mappings.keySet()).allSatisfy(mapping ->
                            assertThat(mapping.getMethodsCondition().getMethods())
                                    .doesNotContain(org.springframework.web.bind.annotation.RequestMethod.POST));
                    var mvc = MockMvcBuilders.webAppContextSetup(context)
                            .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
                    assertions.verify(mvc);
                });
        http.server.verify();
        verifyNoInteractions(unusedOracle);
    }

    @FunctionalInterface
    private interface HttpAssertions {
        void verify(MockMvc mvc) throws Exception;
    }
}
