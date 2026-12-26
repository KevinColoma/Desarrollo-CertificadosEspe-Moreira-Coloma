/**
 * Archivo: Sigi4cDemoAdministrativePolicyTest.java. Modulo: certificados.
 * Capacidades provisionales a nivel de politica, sin endpoints ni operaciones de casos.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.Map;
import java.util.List;
import java.util.HashMap;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cDemoAdministrativePolicy.Permission.*;

class Sigi4cDemoAdministrativePolicyTest {
    private Sigi4cHttpStore store;
    @BeforeEach void open() throws Exception { store = new Sigi4cHttpStore(); }
    @AfterEach void close() { SecurityContextHolder.clearContext(); store.close(); }

    static MockEnvironment environment() {
        var env = new MockEnvironment();
        Sigi4cDemoHost.properties(0).forEach((key, value) -> env.withProperty(key, value.toString()));
        env.setActiveProfiles("mock");
        return env;
    }
    static MockIdentityCatalog catalog() {
        return new MockIdentityCatalog(Map.of("director-demo", 7602L,
                "analista-uno", 7603L, "analista-dos", 7604L));
    }

    @Test void analystHasOnlyAssignedScopeAndCannotEscalateWithAForgedAuthority() throws Exception {
        var policy = policy();
        var actor = new MockPrincipal("analista-uno", 7603, "Andrea Belén Salazar Mora", List.of("ANALISTA"));
        assertThat(policy.permissionsFor(actor)).containsExactly("VIEW_ASSIGNED_EXTERNAL_CASES",
                "START_ASSIGNED_EXTERNAL_CASE",
                "REVIEW_ASSIGNED_EXTERNAL_REQUEST", "DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE", "CLOSE_ASSIGNED_EXTERNAL_CASE");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor, null,
                List.of(new SimpleGrantedAuthority(VIEW_ASSIGNED_EXTERNAL_CASES.name()),
                        new SimpleGrantedAuthority(ASSIGN_EXTERNAL_CASE.name()))));
        assertThat(policy.require(VIEW_ASSIGNED_EXTERNAL_CASES)).isEqualTo(7603);
        assertThatThrownBy(() -> policy.require(ASSIGN_EXTERNAL_CASE)).isInstanceOf(AccessDeniedException.class);
    }

    @Test void directorRegistersCasesAndTheRetiredReceptionActorHasNoCapabilities() throws Exception {
        var policy = policy();
        assertThat(policy.permissionsFor(new MockPrincipal("recepcion-demo", 7601, "Recepcion", List.of("DEMO_RECEPCION"))))
                .isEmpty();
        assertThat(policy.permissionsFor(new MockPrincipal("director-demo", 7602, "Director", List.of("DIRECTOR_INVESTIGACION"))))
                .containsExactly("VIEW_EXTERNAL_CASES", "ASSIGN_EXTERNAL_CASE", "REGISTER_EXTERNAL_CASE","REGISTER_EXTERNAL_CLARIFICATION");
        assertThatThrownBy(() -> policy.require(REGISTER_EXTERNAL_CASE)).isInstanceOf(AccessDeniedException.class);
    }

    @Test void syntheticPdfUsesAnalystReceptionAndExclusiveDirectorSignatureWithoutChangingTheTeacherPermission() throws Exception {
        var env=environment().withProperty("certificates.technical-pdf.enabled","true");
        env.setActiveProfiles("mock","synthetic-pdf");
        var policy=new Sigi4cDemoAdministrativePolicy(env,store.read,catalog());
        assertThat(policy.permissionsFor(new MockPrincipal("director-demo",7602,"Director",List.of("DIRECTOR_INVESTIGACION"))))
                .containsExactly("CONFIRM_EXTERNAL_SIGNATURE","VIEW_DIRECTOR_DASHBOARD");
        assertThat(policy.permissionsFor(new MockPrincipal("analista-uno",7603,"Analista",List.of("ANALISTA"))))
                .contains("REGISTER_EXTERNAL_CASE","REGISTER_EXTERNAL_CLARIFICATION","REVIEW_ASSIGNED_EXTERNAL_REQUEST")
                .doesNotContain("ASSIGN_EXTERNAL_CASE","CONFIRM_EXTERNAL_SIGNATURE","VIEW_DIRECTOR_DASHBOARD","VIEW_EXTERNAL_CASES");
        assertThat(policy.permissionsFor(new MockPrincipal("docente-carlos",7101,"Docente",List.of("DOCENTE"))))
                .containsExactly("GENERATE_OWN_GROUPED_CERTIFICATE");
    }

    @Test void aliasIdAndRoleMustAllMatchWithoutAdminOrAccidentalRoleFallback() throws Exception {
        var policy = policy();
        for (var actor : List.of(
                new MockPrincipal("director-fernando", 7505, "Director", List.of("DIRECTOR_INVESTIGACION", "ADMIN")),
                new MockPrincipal("director-demo", 7505, "Director", List.of("DIRECTOR_INVESTIGACION")),
                new MockPrincipal("director-demo", 7602, "Director", List.of("DEMO_RECEPCION")),
                new MockPrincipal("director-demo", 7602, "Director", List.of("DIRECTOR_FIRMANTE")),
                new MockPrincipal("director-demo", 7602, "Director", List.of("ANALISTA", "ADMIN", "ASSIGN_EXTERNAL_CASE")),
                new MockPrincipal("analista-paula", 7303, "Analista", List.of("ANALISTA")),
                new MockPrincipal("exdocente-demo", 7701, "Exdocente", List.of()))) {
            assertThat(policy.permissionsFor(actor)).isEmpty();
        }
    }

    @ParameterizedTest @ValueSource(strings = {"sigi4c.demo.enabled=false", "certificates.demo-administration.enabled=false",
            "sigi4c.enabled=true", "app.auth.mode=wso2", "app.environment=production", "server.address=0.0.0.0",
            "server.forward-headers-strategy=framework"})
    void rejectsOtherEnvironmentsBeforeOpeningAnyConnection(String setting) {
        var pair = setting.split("=", 2);
        var source = mock(DataSource.class);
        assertThatThrownBy(() -> new Sigi4cDemoAdministrativePolicy(environment().withProperty(pair[0], pair[1]), source, catalog()))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(source);
    }

    @Test void rejectsWso2OrMixedProfilesAndAnExternalPersonInTheLoginCatalog() {
        for (String[] profiles : List.of(new String[]{"wso2"}, new String[]{"mock", "wso2"})) {
            var env = environment(); env.setActiveProfiles(profiles);
            assertThatThrownBy(() -> new Sigi4cDemoAdministrativePolicy(env, store.read, catalog()))
                    .isInstanceOf(IllegalStateException.class);
        }
        var aliases = new HashMap<>(catalog().aliases()); aliases.put("exdocente-demo", 7701L);
        assertThatThrownBy(() -> new Sigi4cDemoAdministrativePolicy(environment(), store.read, new MockIdentityCatalog(aliases)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test void rejectsNonH2MetadataWithoutExecutingSql() throws Exception {
        var source = mock(DataSource.class); var connection = mock(Connection.class); var metadata = mock(DatabaseMetaData.class);
        when(source.getConnection()).thenReturn(connection); when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getDatabaseProductName()).thenReturn("Oracle");
        assertThatThrownBy(() -> new Sigi4cDemoAdministrativePolicy(environment(), source, catalog()))
                .isInstanceOf(IllegalStateException.class);
        verify(connection, never()).prepareStatement(anyString());
    }

    private Sigi4cDemoAdministrativePolicy policy() throws Exception {
        return new Sigi4cDemoAdministrativePolicy(environment(), store.read, catalog());
    }
}
