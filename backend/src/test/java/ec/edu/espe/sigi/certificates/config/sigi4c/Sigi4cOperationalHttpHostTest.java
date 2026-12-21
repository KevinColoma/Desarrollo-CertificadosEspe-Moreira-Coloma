/**
 * Archivo: Sigi4cOperationalHttpHostTest.java. Modulo: certificados.
 * Verifica orden pre-web, autorizaciones y liberacion de recursos sin driver Oracle.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Sigi4cOperationalHttpHostTest {
    static final MockIdentityCatalog CATALOG = new MockIdentityCatalog(Map.of("synthetic", 7101L));
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void cliCannotStartByDefault() {
        assertThatThrownBy(() -> Sigi4cOperationalHttpHost.main(new String[0])).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> Sigi4cOperationalHttpHost.main(new String[]{"--sigi4c.demo.enabled=true"}))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sigi4c.operational.http.enabled=false", "sigi4c.operational.enabled=false",
            "sigi4c.operational.read-checks-authorized=false", "sigi4c.demo.enabled=true", "sigi4c.enabled=true",
            "app.auth.mode=wso2", "app.environment=production", "server.address=0.0.0.0",
            "server.forward-headers-strategy=framework", "server.port=-1", "server.port=65536",
            "sigi4c.operational.jdbc.read-millis=0", "management.server.port=9090",
            "spring.datasource.url=jdbc:unapproved", "sigi4c.authorized-destination.service=xepdb1"})
    void rejectsConfigurationBeforePreparingOrCreatingHttp(String entry) {
        var keyValue = entry.split("=", 2);
        var env = settings().withProperty(keyValue[0], keyValue[1]);
        assertRefused(env, approval(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNREVIEWED", "TLS_REQUIRED"})
    void cannotOverrideUnknownOrTlsRequiredTransport(String transport) {
        var approval = new Sigi4cOperationalHttpHost.Approval(
                Sigi4cOperationalHttpHost.TransportDecision.valueOf(transport), "review", "network", "timeouts",
                CLOCK.instant().plusSeconds(300), "");
        assertRefused(settings(), approval);
    }

    @Test
    void readApprovalCannotEnableWritesOrAnExpiredHost() {
        var readAsWrite = new Sigi4cOperationalHttpHost.Approval(approval(false).transport(), "review", "network", "timeouts",
                CLOCK.instant().plusSeconds(300), "SYNTHETIC-TEST-APPROVAL");
        assertRefused(settings(), readAsWrite);
        assertRefused(settings(), new Sigi4cOperationalHttpHost.Approval(approval(false).transport(),
                "SYNTHETIC-TEST-APPROVAL", "network", "timeouts", CLOCK.instant().plusSeconds(300), ""));
        assertRefused(settings(), new Sigi4cOperationalHttpHost.Approval(approval(false).transport(),
                "review", "network", "timeouts", CLOCK.instant().plusSeconds(300), "review"));
        var expired = new Sigi4cOperationalHttpHost.Approval(approval(false).transport(), "review", "network", "timeouts",
                CLOCK.instant(), "");
        assertRefused(settings(), expired);
    }

    @Test
    void missingAdministrativeReviewsAreNoGo() {
        assertRefused(settings(), new Sigi4cOperationalHttpHost.Approval(approval(false).transport(),
                "", "network", "", CLOCK.instant().plusSeconds(300), ""));
    }

    @Test
    void failedPreparationNeverCreatesAContextOrListener() throws Exception {
        var contexts = mock(Sigi4cOperationalHttpHost.ContextFactory.class);
        int port;
        try (var reservation = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            port = reservation.getLocalPort();
        }
        var env = settings().withProperty("server.port", Integer.toString(port));
        assertThatThrownBy(() -> Sigi4cOperationalHttpHost.start(env, CATALOG, approval(false),
                (e, c, a, p, r, t) -> { throw new SecurityException("Synthetic failed accreditation"); },
                contexts, CLOCK, false)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(contexts);
        assertThatThrownBy(() -> new java.net.Socket("127.0.0.1", port)).isInstanceOf(java.io.IOException.class);
    }

    @Test
    void incompletePreparationAndUnavailableAliasNeverPublishControllers() {
        for (boolean unavailableAlias : List.of(false, true)) {
            var ready = ready();
            if (unavailableAlias) {
                when(ready.identities().resolve("synthetic")).thenReturn(Optional.empty());
            } else {
                when(ready.registration()).thenReturn(null);
            }
            var contexts = mock(Sigi4cOperationalHttpHost.ContextFactory.class);
            assertThatThrownBy(() -> Sigi4cOperationalHttpHost.start(settings(), CATALOG, approval(false),
                    (e, c, a, p, r, t) -> ready, contexts, CLOCK, true)).isInstanceOf(IllegalStateException.class);
            verifyNoInteractions(contexts);
            verify(ready).close();
        }
    }

    @Test
    void onlyCreatesAndEnablesHttpAfterTheWholePreparationAndRefresh() throws Exception {
        var events = new ArrayList<String>();
        var ready = ready();
        var context = mock(AnnotationConfigServletWebServerApplicationContext.class);
        when(context.getWebServer()).thenReturn(mock(WebServer.class));
        var gateRef = new AtomicReference<Sigi4cOperationalHttpHost.Gate>();
        doAnswer(call -> {
            events.add("refresh");
            var response = new MockHttpServletResponse();
            gateRef.get().doFilter(new MockHttpServletRequest(), response, (req, res) -> fail("Early HTTP accepted"));
            assertThat(response.getStatus()).isEqualTo(503);
            return null;
        }).when(context).refresh();
        try (var host = Sigi4cOperationalHttpHost.start(settings(), CATALOG, approval(false),
                (e, c, a, p, r, t) -> { events.add("accredited"); return ready; },
                (e, services, gate, writing) -> {
                    events.add("context");
                    assertThat(e.containsProperty("sigi4c.ro.password")).isFalse();
                    assertThat(e.containsProperty("sigi4c.operational.enabled")).isFalse();
                    assertThat(services.registration()).isSameAs(ready.registration());
                    assertThat(writing).isFalse();
                    gateRef.set(gate);
                    return context;
                }, CLOCK, true)) {
            assertThat(events).containsExactly("accredited", "context", "refresh");
            var response = new MockHttpServletResponse();
            gateRef.get().doFilter(new MockHttpServletRequest(), response, (req, res) -> res.setContentType("accepted"));
            assertThat(response.getContentType()).isEqualTo("accepted");
        }
        var order = inOrder(context, ready);
        order.verify(context).close();
        order.verify(ready).close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"context", "refresh", "close"})
    void errorsCloseHttpBeforeReadyServices(String stage) {
        var ready = ready();
        var context = mock(AnnotationConfigServletWebServerApplicationContext.class);
        var server = mock(WebServer.class);
        when(context.getWebServer()).thenReturn(server);
        if ("refresh".equals(stage)) doThrow(new IllegalStateException("Synthetic listener failure")).when(context).refresh();
        if ("close".equals(stage)) doThrow(new IllegalStateException("Synthetic close failure")).when(context).close();
        Sigi4cOperationalHttpHost.ContextFactory contexts = (e, services, gate, writing) -> {
            if ("context".equals(stage)) throw new IllegalStateException("Synthetic construction failure");
            return context;
        };
        if ("close".equals(stage)) {
            var host = Sigi4cOperationalHttpHost.start(settings(), CATALOG, approval(false),
                    (e, c, a, p, r, t) -> ready, contexts, CLOCK, true);
            host.revoke();
            host.close();
            var order = inOrder(context, server, ready);
            order.verify(context).close();
            order.verify(server).stop();
            order.verify(ready).close();
            verify(ready).close();
        } else {
            assertThatThrownBy(() -> Sigi4cOperationalHttpHost.start(settings(), CATALOG, approval(false),
                    (e, c, a, p, r, t) -> ready, contexts, CLOCK, true)).isInstanceOf(IllegalStateException.class);
            verify(ready).close();
            if ("refresh".equals(stage)) verify(context).close();
        }
    }

    @Test
    void expirationDuringPreparationCannotCreateHttp() {
        var now = new AtomicReference<>(CLOCK.instant());
        Clock clock = new Clock() {
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId zone) { return this; }
            public Instant instant() { return now.get(); }
        };
        var ready = ready();
        var contexts = mock(Sigi4cOperationalHttpHost.ContextFactory.class);
        assertThatThrownBy(() -> Sigi4cOperationalHttpHost.start(settings(), CATALOG, approval(false),
                (e, c, a, p, r, t) -> { now.set(CLOCK.instant().plusSeconds(600)); return ready; },
                contexts, clock, true)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(contexts);
        verify(ready).close();
        verify(ready, never()).identities();
    }

    @Test
    void requestGateRejectsExpiredAuthorizationWithoutInvokingSecurityOrBusiness() throws Exception {
        var gate = new Sigi4cOperationalHttpHost.Gate(CLOCK, CLOCK.instant());
        gate.accepting.set(true);
        var response = new MockHttpServletResponse();
        gate.doFilter(new MockHttpServletRequest(), response, (request, res) -> fail("Expired request accepted"));
        assertThat(response.getStatus()).isEqualTo(503);
    }

    static MockEnvironment settings() {
        return Sigi4cOperationalPreparationTest.settings().withProperty("sigi4c.operational.http.enabled", "true")
                .withProperty("server.port", "0").withProperty("sigi4c.operational.jdbc.connect-millis", "2500")
                .withProperty("sigi4c.operational.jdbc.outbound-millis", "5000")
                .withProperty("sigi4c.operational.jdbc.login-seconds", "5")
                .withProperty("sigi4c.operational.jdbc.read-millis", "15000");
    }
    static Sigi4cOperationalHttpHost.Approval approval(boolean writing) {
        return new Sigi4cOperationalHttpHost.Approval(Sigi4cOperationalHttpHost.TransportDecision.TCP_LAB_EXPLICITLY_APPROVED,
                "SYNTHETIC-HTTP-REVIEW", "SYNTHETIC-NETWORK-REVIEW", "SYNTHETIC-TIMEOUT-REVIEW",
                CLOCK.instant().plusSeconds(300), writing ? "SYNTHETIC-WRITE-REVIEW" : "");
    }
    private static Sigi4cOperationalPreparation.ReadyServices ready() {
        var ready = mock(Sigi4cOperationalPreparation.ReadyServices.class);
        var identities = mock(MockIdentityService.class);
        when(identities.resolve("synthetic")).thenReturn(Optional.of(new MockPrincipal("synthetic", 7101,
                "Synthetic", List.of("DOCENTE"))));
        when(ready.identities()).thenReturn(identities);
        when(ready.portfolio()).thenReturn(mock(ParticipationQueryService.class));
        when(ready.tracking()).thenReturn(mock(InternalRequestQueryService.class));
        when(ready.registration()).thenReturn(mock(InternalRequestCommandService.class));
        return ready;
    }
    private static void assertRefused(MockEnvironment env, Sigi4cOperationalHttpHost.Approval approval) {
        var preparation = mock(Sigi4cOperationalHttpHost.Preparation.class);
        var contexts = mock(Sigi4cOperationalHttpHost.ContextFactory.class);
        assertThatThrownBy(() -> Sigi4cOperationalHttpHost.start(env, CATALOG, approval, preparation, contexts, CLOCK, true))
                .isInstanceOf(RuntimeException.class);
        verifyNoInteractions(preparation, contexts);
    }
}
