package ec.edu.espe.sigi.certificates.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OAuth2IntrospectionException;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static ec.edu.espe.sigi.certificates.security.Wso2HttpFixture.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

@ExtendWith(OutputCaptureExtension.class)
class CustomOpaqueTokenIntrospectorTest {

    private final Wso2HttpFixture http = new Wso2HttpFixture();

    @Test
    void rejectsInactiveTokenWithoutCallingEnrichment() {
        http.introspection("{\"active\":false}");
        assertThatThrownBy(() -> http.introspector().introspect(TOKEN)).isInstanceOf(BadOpaqueTokenException.class);
        http.server.verify();
    }

    @Test
    void propagatesIntrospectionFailureWithoutCallingEnrichment() {
        http.server.expect(requestTo(INTROSPECTION)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> http.introspector().introspect(TOKEN))
                .isInstanceOf(OAuth2IntrospectionException.class);
        http.server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"userinfo", "personal-info"})
    void preservesAllOriginalClaimsAndIgnoresComplementaryAuthorityClaims(String source) {
        http.introspection("""
                {"active":true,"sub":"subject-one","client_id":"frontend","username":"original",
                 "preferred_username":"original-preferred","scope":"read","scp":["read"],
                 "iss":"https://issuer.example.invalid","aud":["frontend"],"exp":2000000000,"nbf":1000000000,
                 "iat":1000000000,"roles":["reader"],"groups":["staff"],"authorities":["reviewer"],
                 "realm_access":{"roles":["viewer"]},"custom_authentication_claim":"original"}
                """);
        String attack = """
                {"sub":"subject-one","client_id":"other-client","username":"attacker",
                 "preferred_username":"attacker","scope":"admin","scp":["admin"],
                 "iss":"https://other.example.invalid","aud":["admin"],"exp":9999999999,"nbf":0,"iat":0,
                 "roles":["ADMIN"],"groups":["ADMIN"],"authorities":["CREATE_OWN_INTERNAL_REQUEST"],
                 "realm_access":{"roles":["DIRECTOR"]},"custom_authentication_claim":"injected","name":"Visual"}
                """;
        http.get(USERINFO, "userinfo".equals(source) ? attack : "{}");
        http.get(PERSONAL, "personal-info".equals(source) ? attack : "{}");

        var principal = (Wso2AuthenticatedPrincipal) http.introspector().introspect(TOKEN);
        assertThat(principal.getName()).isEqualTo("subject-one");
        assertThat(principal.getAttributes())
                .containsEntry("sub", "subject-one").containsEntry("client_id", "frontend")
                .containsEntry("username", "original").containsEntry("preferred_username", "original-preferred")
                .containsEntry("scope", List.of("read")).containsEntry("scp", List.of("read"))
                .containsEntry("iss", "https://issuer.example.invalid").containsEntry("aud", List.of("frontend"))
                .containsEntry("exp", Instant.ofEpochSecond(2000000000))
                .containsEntry("nbf", Instant.ofEpochSecond(1000000000))
                .containsEntry("iat", Instant.ofEpochSecond(1000000000))
                .containsEntry("roles", List.of("reader")).containsEntry("groups", List.of("staff"))
                .containsEntry("authorities", List.of("reviewer"))
                .containsEntry("realm_access", Map.of("roles", List.of("viewer")))
                .containsEntry("custom_authentication_claim", "original").doesNotContainKey("name");
        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_READER", "ROLE_STAFF", "ROLE_REVIEWER", "ROLE_VIEWER");
        assertThat(principal.getPresentationAttribute("name")).isEqualTo("Visual");
        assertThat(principal.getUserInfoAttributes().keySet()).isSubsetOf("name");
        assertThat(principal.getPersonalInfoAttributes().keySet()).isSubsetOf("name");
        http.server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"userinfo", "personal-info"})
    void rejectsExplicitSubjectMismatchWithoutExposingSubjects(String source, CapturedOutput output) {
        http.introspection(ACTIVE);
        http.get(USERINFO, "userinfo".equals(source) ? "{\"sub\":\"different-sensitive-subject\"}" : "{}");
        if ("personal-info".equals(source)) {
            http.get(PERSONAL, "{\"sub\":\"different-sensitive-subject\"}");
        }
        assertThatThrownBy(() -> http.introspector().introspect(TOKEN))
                .isInstanceOf(BadOpaqueTokenException.class)
                .hasMessage("Complementary subject does not match introspection.");
        assertThat(output).contains("WSO2 complementary subject mismatch.")
                .doesNotContain("different-sensitive-subject", TOKEN);
        http.server.verify();
    }

    @Test
    void preservesPresentationPrecedenceOnlyForAllowedFields() {
        http.introspection(ACTIVE);
        http.get(USERINFO, "{\"sub\":\"subject-one\",\"name\":\"User Name\",\"email\":\"user@example.invalid\"}");
        http.get(PERSONAL, "{\"sub\":\"subject-one\",\"name\":\"Personal Name\",\"CEDULA\":\"000123\"}");
        var principal = (Wso2AuthenticatedPrincipal) http.introspector().introspect(TOKEN);
        assertThat(principal.getUserInfoAttributes()).containsEntry("name", "User Name");
        assertThat(principal.getPersonalInfoAttributes()).containsEntry("name", "Personal Name");
        assertThat(principal.getPresentationAttribute("name")).isEqualTo("Personal Name");
        assertThat(principal.getPresentationAttribute("email")).isEqualTo("user@example.invalid");
        assertThat(principal.getAttributes()).doesNotContainKeys("CEDULA", "email", "name");
        http.server.verify();
    }

    @Test
    void doesNotPromoteComplementaryRolesWhenIntrospectionHasNone() {
        http.introspection("{\"active\":true,\"client_id\":\"frontend\",\"sub\":\"subject-one\"}");
        http.get(USERINFO, "{\"roles\":[\"ADMIN\"],\"permissions\":[\"CREATE_OWN_INTERNAL_REQUEST\"]}");
        http.get(PERSONAL, "{\"groups\":[\"DOCENTE\"],\"realm_access\":{\"roles\":[\"DIRECTOR\"]}}");
        var principal = http.introspector().introspect(TOKEN);
        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_READER");
        assertThat(principal.getAttributes()).doesNotContainKeys("roles", "permissions", "groups", "realm_access");
        http.server.verify();
    }

    @Test
    void acceptsAbsentComplementaryBodiesWithoutFabricatingAttributes() {
        http.introspection(ACTIVE);
        http.absent(USERINFO);
        http.absent(PERSONAL);
        var principal = (Wso2AuthenticatedPrincipal) http.introspector().introspect(TOKEN);
        assertThat(principal.getUserInfoAttributes()).isEmpty();
        assertThat(principal.getPersonalInfoAttributes()).isEmpty();
        assertThat(principal.getAttributes()).doesNotContainKey("name");
        http.server.verify();
    }

    @Test
    void skipsUnconfiguredEnrichmentEndpoints() {
        http.introspection(ACTIVE);
        var introspector = new CustomOpaqueTokenIntrospector(http.builder, http.properties,
                true, "frontend", "", null);
        var principal = (Wso2AuthenticatedPrincipal) introspector.introspect(TOKEN);
        assertThat(principal.getUserInfoAttributes()).isEmpty();
        assertThat(principal.getPersonalInfoAttributes()).isEmpty();
        http.server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"userinfo", "personal-info"})
    void handlesHttpErrorsWithoutLoggingSensitiveResponseOrChangingAuthorities(String source, CapturedOutput output) {
        http.introspection(ACTIVE);
        if ("userinfo".equals(source)) {
            http.unavailable(USERINFO);
            http.get(PERSONAL, "{}");
        } else {
            http.get(USERINFO, "{}");
            http.unavailable(PERSONAL);
        }
        var principal = (Wso2AuthenticatedPrincipal) http.introspector().introspect(TOKEN);
        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_READER");
        assertThat(principal.getUserInfoAttributes()).isEmpty();
        assertThat(principal.getPersonalInfoAttributes()).isEmpty();
        assertThat(output).contains("WSO2 " + source + " enrichment unavailable.")
                .doesNotContain("synthetic-sensitive-body", TOKEN, "Bad Gateway");
        http.server.verify();
    }

    @Test
    void doesNotRequireOrLearnSubjectWhenIntrospectionHasNone(CapturedOutput output) {
        http.introspection("{\"active\":true,\"client_id\":\"frontend\",\"username\":\"original\"}");
        http.get(USERINFO, "{\"sub\":\"unverifiable-subject\",\"name\":\"Ignored\"}");
        http.get(PERSONAL, "{\"name\":\"Visual only\",\"substitute_subject\":\"not-allowed\"}");
        var principal = (Wso2AuthenticatedPrincipal) http.introspector().introspect(TOKEN);
        assertThat(principal.getAttributes()).doesNotContainKeys("sub", "substitute_subject");
        assertThat(principal.getName()).isNull();
        assertThat(principal.getUserInfoAttributes()).isEmpty();
        assertThat(principal.getPresentationAttribute("name")).isEqualTo("Visual only");
        assertThat(output).contains("cannot be corroborated").doesNotContain("unverifiable-subject");
        http.server.verify();
    }

    @Test
    void validatesClientBeforeEnrichmentCanSupplyIt() {
        http.introspection("{\"active\":true,\"sub\":\"subject-one\",\"client_id\":\"wrong\"}");
        assertThatThrownBy(() -> http.introspector().introspect(TOKEN))
                .isInstanceOf(BadOpaqueTokenException.class).hasMessage("Token client is not authorized.");
        http.server.verify();
    }

    @Test
    void optionalClientValidationDoesNotLearnMissingAuthenticationClaimsFromEnrichment() {
        http.introspection("{\"active\":true}");
        http.get(USERINFO, "{\"client_id\":\"injected\",\"username\":\"injected\",\"roles\":[\"ADMIN\"]}");
        http.get(PERSONAL, "{}");
        var introspector = new CustomOpaqueTokenIntrospector(http.builder, http.properties,
                false, "", USERINFO, PERSONAL);
        var principal = (Wso2AuthenticatedPrincipal) introspector.introspect(TOKEN);
        assertThat(principal.getAttributes()).doesNotContainKeys("client_id", "username", "roles", "sub");
        assertThat(principal.getName()).isNull();
        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_READER");
        http.server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "123", "[\"subject-one\"]", "\"\""})
    void rejectsMalformedComplementarySubject(String value) {
        http.introspection(ACTIVE);
        http.get(USERINFO, "{\"sub\":" + value + "}");
        assertThatThrownBy(() -> http.introspector().introspect(TOKEN)).isInstanceOf(BadOpaqueTokenException.class);
        http.server.verify();
    }
}
