/**
 * Archivo: Sigi4cSyntheticIssuanceTest.java. Modulo: certificados.
 * H2 efimera: emision positiva/negativa, rollback, reintentos y carrera del mismo par.
 * No Oracle, imagenes, emision institucional ni reutilizacion de datos de una sesion manual.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapperImpl;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.*;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cSyntheticIssuanceTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneId.of("America/Guayaquil"));

    @BeforeEach void prepare() throws Exception {
        store = new Sigi4cHttpStore();
        jdbc = new JdbcTemplate(store.owner);
        authenticate();
    }
    @AfterEach void close() { SecurityContextHolder.clearContext(); store.close(); }

    @Test void positiveScenarioIssuesOnceWithBackendIdentifierAndClock() throws Exception {
        var service = service(true, () -> {});
        var first = service.register(8104);
        assertThat(first.created()).isTrue();
        assertThat(first.request().status()).isEqualTo("EMITIDA");
        assertThat(first.request().certificate().identifier()).isEqualTo("SYNTHETIC-LAB-" + first.request().requestId());
        assertThat(first.request().certificate().issuedAt()).isEqualTo(OffsetDateTime.parse("2026-12-05T07:00:00-05:00"));
        for (int i = 0; i < 3; i++) {
            var replay = service.register(8104);
            assertThat(replay.created()).isFalse();
            assertThat(replay.request()).isEqualTo(first.request());
        }
        assertThat(store.countPair(7101, 8104)).isEqualTo(1);
        assertThat(certificatesFor(8104)).isEqualTo(1);
    }

    @Test void negativeScenarioRemainsRegisteredAndNeverGetsACertificate() throws Exception {
        var service = service(true, () -> { throw new AssertionError("Negative scenario must not insert."); });
        var result = service.register(8105);
        assertThat(result.request().status()).isEqualTo("REGISTRADA");
        assertThat(result.request().certificate()).isNull();
        assertThat(service.register(8105).request()).isEqualTo(result.request());
        assertThat(store.countPair(7101, 8105)).isEqualTo(1);
        assertThat(certificatesFor(8105)).isZero();
    }

    @Test void errorAfterCertificateInsertRollsBackBothRowsAndRetryIsSafe() throws Exception {
        var failing = service(true, () -> { throw new IllegalStateException("forced failure"); });
        assertThatThrownBy(() -> failing.register(8104))
                .isInstanceOf(org.springframework.dao.TransientDataAccessResourceException.class);
        assertThat(store.countPair(7101, 8104)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO", Long.class)).isEqualTo(1);
        var recovered = service(true, () -> {}).register(8104);
        assertThat(recovered.created()).isTrue();
        assertThat(recovered.request().status()).isEqualTo("EMITIDA");
        assertThat(certificatesFor(8104)).isEqualTo(1);
    }

    @Test void concurrentClicksConvergeOnOneCommittedRequestAndCertificate() throws Exception {
        var service = service(true, () -> {});
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            Callable<InternalRequestCommandService.Result> send = () -> {
                authenticate(); start.await();
                try { return service.register(8104); } finally { SecurityContextHolder.clearContext(); }
            };
            var a = pool.submit(send); var b = pool.submit(send); start.countDown();
            var one = a.get(15, TimeUnit.SECONDS); var two = b.get(15, TimeUnit.SECONDS);
            assertThat(one.request()).isEqualTo(two.request());
            assertThat(List.of(one.created(), two.created())).containsExactlyInAnyOrder(true, false);
            assertThat(store.countPair(7101, 8104)).isEqualTo(1);
            assertThat(certificatesFor(8104)).isEqualTo(1);
        } finally { pool.shutdownNow(); pool.awaitTermination(5, TimeUnit.SECONDS); }
    }

    @Test void theExistingConstructorHasNoImplicitIssuanceContinuation() throws Exception {
        var result = service(false, () -> {}).register(8104);
        assertThat(result.request().status()).isEqualTo("REGISTRADA");
        assertThat(result.request().certificate()).isNull();
    }

    @Test void anExistingRegisteredRequestIsNotReevaluatedOnReplay() throws Exception {
        var original = service(false, () -> {}).register(8104);
        var replay = service(true, () -> { throw new AssertionError("Must not reevaluate existing data."); }).register(8104);
        assertThat(replay.created()).isFalse();
        assertThat(replay.request()).isEqualTo(original.request());
        assertThat(certificatesFor(8104)).isZero();
    }

    @Test void inconsistentCategoryTargetRollsBackTheNewRegistration() throws Exception {
        jdbc.update("DELETE FROM SIGI4C_OWNER.LIBRO WHERE id_actividad=8901");
        assertThatThrownBy(() -> service(true, () -> {}).register(8104))
                .isInstanceOf(org.springframework.dao.TransientDataAccessResourceException.class);
        assertThat(store.countPair(7101, 8104)).isZero();
        assertThat(certificatesFor(8104)).isZero();
    }

    @Test void rejectsNonH2SourcesWithoutExecutingBusinessSql() throws Exception {
        var source = mock(DataSource.class); var connection = mock(Connection.class);
        var metadata = mock(DatabaseMetaData.class);
        when(source.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getDatabaseProductName()).thenReturn("Oracle");
        assertThatThrownBy(() -> new Sigi4cSyntheticIssuanceRepository(source)).isInstanceOf(IllegalStateException.class);
        verify(connection, never()).prepareStatement(anyString());
    }

    private InternalRequestCommandService service(boolean automatic, Runnable fault) throws Exception {
        var mapper = new InternalRequestMapperImpl();
        ReflectionTestUtils.setField(mapper, "businessZone", clock.getZone());
        var requests = new Sigi4cSyntheticCommandRepository(store.register, clock);
        var access = new OwnResourceAccess();
        var manager = new JdbcTransactionManager(store.register);
        return automatic ? new InternalRequestCommandService(requests, access, mapper, manager,
                new Sigi4cSyntheticIssuanceService(requests, new Sigi4cSyntheticIssuanceRepository(store.register),
                        access, clock, fault)) : new InternalRequestCommandService(requests, access, mapper, manager);
    }
    private long certificatesFor(long participation) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO c
                JOIN SIGI4C_OWNER.SOLICITUD_CERTIFICADO s ON s.id_solicitud=c.id_solicitud
                WHERE s.id_persona=7101 AND s.id_participacion=?
                """, Long.class, participation);
    }
    private static void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new MockPrincipal("docente-carlos", 7101, "Carlos Alberto Andrade Vega", List.of("DOCENTE")), null,
                List.of(new SimpleGrantedAuthority("CREATE_OWN_INTERNAL_REQUEST"))));
    }
}
