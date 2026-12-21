package ec.edu.espe.sigi.certificates.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthentication;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.CREATE_OWN_INTERNAL_REQUEST;
import static org.assertj.core.api.Assertions.*;

class Wso2AuthenticatedPrincipalTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @SuppressWarnings("unchecked")
    void freezesOriginalNestedMapsListsSetsPresentationAndAuthorities() {
        var roles = new ArrayList<>(List.of("READER"));
        var groups = new LinkedHashSet<>(Set.of("STAFF"));
        var nested = new LinkedHashMap<String, Object>(Map.of("roles", roles, "groups", groups));
        var original = new LinkedHashMap<String, Object>(Map.of("sub", "subject-one", "realm_access", nested));
        var user = new LinkedHashMap<String, Object>(Map.of("name", "User"));
        var personal = new LinkedHashMap<String, Object>(Map.of("name", "Personal"));
        GrantedAuthority mutableAuthority = () -> roles.get(0);
        var authorities = new ArrayList<GrantedAuthority>(List.of(mutableAuthority));
        var principal = new Wso2AuthenticatedPrincipal("subject-one", original, user, personal, authorities);

        original.clear();
        nested.clear();
        roles.set(0, "ADMIN");
        groups.clear();
        user.clear();
        personal.clear();
        authorities.clear();

        assertThat(principal.getIntrospectionAttributes()).containsEntry("sub", "subject-one");
        var frozenNested = (Map<String, Object>) principal.getAttributes().get("realm_access");
        assertThat(frozenNested).containsEntry("roles", List.of("READER")).containsEntry("groups", Set.of("STAFF"));
        assertThat(principal.getUserInfoAttributes()).containsEntry("name", "User");
        assertThat(principal.getPersonalInfoAttributes()).containsEntry("name", "Personal");
        assertThat(principal.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("READER");
        assertThatThrownBy(() -> principal.getAttributes().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(frozenNested::clear).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> ((List<?>) frozenNested.get("roles")).clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> ((Set<?>) frozenNested.get("groups")).clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> principal.getUserInfoAttributes().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> principal.getPersonalInfoAttributes().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> principal.getAuthorities().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"access_token", "refresh_token", "client_secret", "password", "Authorization"})
    void refusesUnexpectedCredentialsInsteadOfRetainingThem(String key) {
        assertThatThrownBy(() -> new Wso2AuthenticatedPrincipal("subject-one",
                Map.of("sub", "subject-one", "nested", Map.of(key, "synthetic-secret")),
                Map.of(), Map.of(), List.of()))
                .isInstanceOf(BadOpaqueTokenException.class)
                .hasMessage("Unexpected credential in introspection attributes.");
    }

    @Test
    void rejectsUnsupportedMutableEvidenceAndDropsStructuredPresentation() {
        assertThatThrownBy(() -> new Wso2AuthenticatedPrincipal("subject-one",
                Map.of("custom", new StringBuilder("mutable")), Map.of(), Map.of(), List.of()))
                .isInstanceOf(BadOpaqueTokenException.class);
        var principal = new Wso2AuthenticatedPrincipal("subject-one", Map.of("sub", "subject-one"),
                Map.of("name", List.of("not-text"), "new_claim", "ignored", "access_token", "ignored"),
                Map.of(), List.of());
        assertThat(principal.getUserInfoAttributes()).isEmpty();
        assertThat(principal.toString()).doesNotContain("subject-one");
    }

    @Test
    void genericAndTypedPrincipalsDoNotAccreditAPersonEvenWithAForgedPermission() {
        List<GrantedAuthority> permission = List.of(new SimpleGrantedAuthority(CREATE_OWN_INTERNAL_REQUEST.name()));
        var generic = new DefaultOAuth2AuthenticatedPrincipal(
                Map.of("sub", "subject-one", "ID_PERSONA", 123), permission);
        var typed = new Wso2AuthenticatedPrincipal("subject-one", Map.of("sub", "subject-one"),
                Map.of("ID_PERSONA", 123), Map.of(), permission);
        for (var principal : List.of(generic, typed)) {
            var token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "synthetic", null, null);
            SecurityContextHolder.getContext().setAuthentication(
                    new BearerTokenAuthentication(principal, token, permission));
            assertThatThrownBy(() -> new OwnResourceAccess().requireOwnerId(CREATE_OWN_INTERNAL_REQUEST))
                    .isInstanceOf(AccessDeniedException.class);
        }
        assertThat(generic).isNotInstanceOf(Wso2AuthenticatedPrincipal.class);
    }
}
