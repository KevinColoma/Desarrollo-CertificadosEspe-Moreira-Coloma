/**
 * Archivo: Sigi4cSessionBrowserFixture.java. Modulo certificados.
 * Doble de servicios en memoria bajo MVC y Spring Security reales para Angular.
 * Solo classpath de pruebas: no DataSource, Oracle, H2, transacciones ni COMMIT.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationPageResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationSummaryResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestPageResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public final class Sigi4cSessionBrowserFixture {
    private Sigi4cSessionBrowserFixture() {}

    public static void main(String[] args) throws Exception {
        if (!List.of(args).equals(List.of("--simulated-session-http-only"))) throw new IllegalArgumentException();
        ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME))
                .setLevel(ch.qos.logback.classic.Level.WARN);
        var env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        env.getPropertySources().addFirst(new MapPropertySource("simulated-session-only", Map.of(
                "app.auth.mode", "mock", "app.environment", "local", "server.address", "127.0.0.1",
                "server.port", "18087", "server.forward-headers-strategy", "none",
                "server.servlet.session.cookie.name", "SIGI4C_ORACLE_LAB_SESSION",
                "app.auth.mock.aliases.lab-docente-a", 11L)));
        env.setActiveProfiles("mock");
        var identities = new MockIdentityService(new MockIdentityCatalog(Map.of("lab-docente-a", 11L)),
                id -> Optional.of(new PersonIdentityDTO(11L, "LAB4C", "DOC-A", List.of("DOCENTE"))));
        var portfolio = mock(ParticipationQueryService.class);
        var tracking = mock(InternalRequestQueryService.class);
        var commands = mock(InternalRequestCommandService.class);
        var created = new AtomicReference<InternalRequestResponseDTO>();
        var summary = new ParticipationSummaryResponseDTO(8L, "LIBRO", "Libro ficticio 4C", "REGISTRADA",
                null, null, null, List.of("Autora"));
        when(portfolio.list(any())).thenReturn(new ParticipationPageResponseDTO(List.of(summary), 0, 10, 1, 1));
        when(portfolio.detail(8L)).thenReturn(new ParticipationDetailResponseDTO(8L, "LIBRO", "Libro ficticio 4C",
                "REGISTRADA", null, null, "LAB4C-NEW", List.of(), null,
                new ParticipationDetailResponseDTO.Activity(1L, "Libro ficticio 4C", null, null), List.of()));
        when(tracking.list(any())).thenAnswer(call -> {
            var item = created.get();
            return new InternalRequestPageResponseDTO(item == null ? List.of() : List.of(item), 0, 10,
                    item == null ? 0 : 1, item == null ? 0 : 1);
        });
        when(commands.register(8L)).thenAnswer(call -> {
            if (created.get() != null) throw new IllegalStateException("The simulated test permits one invocation.");
            var item = new InternalRequestResponseDTO(9001L, 8L, "REGISTRADA",
                    OffsetDateTime.parse("2026-12-03T12:00:00-05:00"), null);
            created.set(item);
            return new InternalRequestCommandService.Result(item, true);
        });
        var services = new Sigi4cOperationalHttpHost.Services(identities, portfolio, tracking, commands);
        var gate = new Sigi4cOperationalHttpHost.Gate(Clock.systemUTC(), Instant.now().plusSeconds(180));
        try (var context = Sigi4cOperationalWebContext.create(env, services, gate, true)) {
            context.refresh();
            if (!context.getBeansOfType(DataSource.class).isEmpty()) throw new IllegalStateException("No database is allowed.");
            gate.accepting.set(true);
            System.out.println("SIMULATED_SESSION_HTTP_READY"); System.out.flush();
            String command = new BufferedReader(new InputStreamReader(System.in)).readLine();
            if (!"STOP".equals(command)) throw new IllegalArgumentException();
            verify(commands, times(1)).register(8L);
        }
        System.out.println("SIMULATED_SESSION_HTTP_CLOSED");
    }
}
