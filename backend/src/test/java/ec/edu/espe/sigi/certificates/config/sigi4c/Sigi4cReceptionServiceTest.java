package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.*;
import ec.edu.espe.sigi.certificates.core.repository.reception.*;
import ec.edu.espe.sigi.certificates.core.service.reception.ReceptionService;
import ec.edu.espe.sigi.certificates.core.exception.*;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cReceptionServiceTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    private JdbcReceptionRepository repository;
    private ValidatorFactory validation;
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-06T12:00:00Z"), ZoneOffset.UTC);
    @BeforeEach void open() throws Exception {
        store = new Sigi4cHttpStore(); jdbc = new JdbcTemplate(store.owner);
        repository = new JdbcReceptionRepository(store.owner, 7701);
        validation = Validation.buildDefaultValidatorFactory();
    }
    @AfterEach void close() { validation.close(); store.close(); }
    private ReceptionService service(ReceptionRepository repo, long actor) {
        return new ReceptionService(repo, () -> actor, new JdbcTransactionManager(store.owner), clock, validation.getValidator());
    }
    private Create input(List<Long> participations) {
        return new Create(7701L, "exdocente@example.test", "Solicitud de certificados",
                "Solicito tres certificados de investigación.", OffsetDateTime.parse("2026-12-05T09:00:00-05:00"), participations);
    }
    private Create input() { return input(List.of(8301L, 8302L, 8303L)); }
    @Test void createsOneReceivedCaseThreeRegisteredRequestsAndNoCertificate() {
        var service = service(repository, 7601); var key = UUID.randomUUID();
        assertThat(service.applicant("SYNTHETIC-EXT-1").participations())
                .extracting(Participation::participationId).containsExactly(8301L, 8302L, 8303L);
        var result = service.register(key, input());
        assertThat(result.created()).isTrue();
        assertThat(result.detail().state()).isEqualTo("RECIBIDO");
        assertThat(result.detail().receivedAt()).isEqualTo(LocalDateTime.parse("2026-12-05T09:00:00"));
        assertThat(result.detail().requests()).hasSize(3).allMatch(r -> r.state().equals("REGISTRADA"));
        assertThat(service.detail(result.detail().caseId(), key)).isEqualTo(result.detail());
        assertThat(service.applicant("SYNTHETIC-EXT-1").participations()).isEmpty();
        assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(2);
        assertThat(count("SOLICITUD_CERTIFICADO")).isEqualTo(7);
        assertThat(count("CERTIFICADO")).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT fecha_solicitud FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO WHERE id_caso=?",
                LocalDateTime.class, result.detail().caseId()))
                .containsOnly(LocalDateTime.parse("2026-12-06T07:00:00"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO WHERE id_analista IS NOT NULL OR id_asignador IS NOT NULL", Long.class)).isZero();
    }
    @Test void replaysTheSameKeyAndPayloadEvenWhenSelectionOrderChanges() {
        var service = service(repository, 7601); var key = UUID.randomUUID();
        var first = service.register(key, input());
        var replay = service.register(key, input(List.of(8303L, 8301L, 8302L)));
        assertThat(replay.created()).isFalse(); assertThat(replay.detail()).isEqualTo(first.detail());
        assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(2);
    }
    @Test void rejectsReuseOfKeyWithDifferentDataAndGlobalParticipationDuplicates() {
        var service = service(repository, 7601); var key = UUID.randomUUID();
        service.register(key, input());
        assertThatThrownBy(() -> service.register(key, input(List.of(8301L)))).isInstanceOf(ReceptionService.Conflict.class);
        assertThatThrownBy(() -> service.register(UUID.randomUUID(), input())).isInstanceOf(ReceptionService.Conflict.class);
        assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(2);
        assertThat(count("DEMO_RECEPCION_REGISTRO")).isEqualTo(1);
    }
    @Test void subjectAndPersonDoNotIdentifyACorrespondenceUniquely() {
        var service = service(repository, 7601);
        var first = service.register(UUID.randomUUID(), input(List.of(8301L)));
        var second = service.register(UUID.randomUUID(), input(List.of(8302L)));
        assertThat(first.detail().caseId()).isNotEqualTo(second.detail().caseId());
    }
    @Test void rejectsForeignParticipationsAndUnknownApplicantsWithoutInserts() {
        var service = service(repository, 7601);
        assertThatThrownBy(() -> service.register(UUID.randomUUID(), input(List.of(8104L, 8301L))))
                .isInstanceOf(ReceptionService.Conflict.class);
        var changed = new Create(7101L, input().sender(), input().subject(), input().summary(), input().receivedAt(), List.of(8301L));
        assertThatThrownBy(() -> service.register(UUID.randomUUID(), changed)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.applicant("SYNTHETIC-6A")).isInstanceOf(ResourceNotFoundException.class);
        unchanged();
    }
    @Test void rejectsMalformedSelectionsAndFutureDatesBeforeWriting() {
        var service = service(repository, 7601);
        for (var selection : List.of(List.<Long>of(), List.of(8301L, 8301L), List.of(-1L))) {
            assertThatThrownBy(() -> service.register(UUID.randomUUID(), input(selection))).isInstanceOf(BusinessException.class);
        }
        var future = new Create(7701L, input().sender(), input().subject(), input().summary(),
                OffsetDateTime.parse("2027-01-01T00:00:00Z"), input().participationIds());
        assertThatThrownBy(() -> service.register(UUID.randomUUID(), future)).isInstanceOf(BusinessException.class);
        unchanged();
    }
    @Test void rollsBackCaseAndFirstRequestWhenTheSecondInsertFailsThenAllowsRetry() {
        var failing = spy(repository); var calls = new AtomicInteger();
        doAnswer(invocation -> {
            if (calls.incrementAndGet() == 2) throw new IllegalStateException("fallo intermedio de prueba");
            return invocation.callRealMethod();
        }).when(failing).insertRequest(anyLong(), anyLong(), anyLong(), any());
        var key = UUID.randomUUID();
        assertThatThrownBy(() -> service(failing, 7601).register(key, input())).isInstanceOf(IllegalStateException.class);
        unchanged();
        assertThat(service(repository, 7601).register(key, input()).detail().requests()).hasSize(3);
        noOrphans();
    }
    @Test void rollsBackAllRowsIfReceiptPersistenceFails() {
        var failing = spy(repository);
        doThrow(new IllegalStateException("fallo recibo")).when(failing).insertReceipt(any(), anyLong(), anyString(), anyLong(), anyString());
        assertThatThrownBy(() -> service(failing, 7601).register(UUID.randomUUID(), input())).isInstanceOf(IllegalStateException.class);
        unchanged();
    }
    @Test void limitsConfirmationToActorKeyAndExactCase() {
        var key = UUID.randomUUID(); var result = service(repository, 7601).register(key, input());
        assertThatThrownBy(() -> service(repository, 7602).detail(result.detail().caseId(), key)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service(repository, 7601).detail(9601, key)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service(repository, 7601).detail(result.detail().caseId(), UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }
    @Test void authenticatesBeforeEveryReadOrWrite() {
        var repo = mock(ReceptionRepository.class);
        var service = new ReceptionService(repo, () -> { throw new org.springframework.security.access.AccessDeniedException("denied"); },
                new JdbcTransactionManager(store.owner), clock, validation.getValidator());
        assertThatThrownBy(() -> service.applicant("SYNTHETIC-EXT-1")).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThatThrownBy(() -> service.register(UUID.randomUUID(), input())).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThatThrownBy(() -> service.detail(12000, UUID.randomUUID())).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        verifyNoInteractions(repo);
    }
    @Test void concurrentSameKeyCreatesExactlyOneCaseAndReturnsTheSameResult() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var key = UUID.randomUUID(); var service = service(repository, 7601); var start = new CountDownLatch(1);
            Callable<Result> call = () -> { start.await(); return service.register(key, input()); };
            var one = pool.submit(call); var two = pool.submit(call); start.countDown();
            var a = one.get(10, TimeUnit.SECONDS); var b = two.get(10, TimeUnit.SECONDS);
            assertThat(a.detail()).isEqualTo(b.detail()); assertThat(a.created()).isNotEqualTo(b.created());
            assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(2); noOrphans();
        } finally { pool.shutdownNow(); }
    }
    private long count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER."+table, Long.class); }
    @Test void concurrentDifferentKeysCannotCreateADuplicateOrAnEmptyCase() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var service = service(repository, 7601); var start = new CountDownLatch(1);
            Callable<Boolean> call = () -> {
                start.await();
                try { return service.register(UUID.randomUUID(), input()).created(); }
                catch (ReceptionService.Conflict expected) { return false; }
            };
            var one = pool.submit(call); var two = pool.submit(call); start.countDown();
            assertThat(one.get(10, TimeUnit.SECONDS)).isNotEqualTo(two.get(10, TimeUnit.SECONDS));
            assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(2);
            assertThat(count("DEMO_RECEPCION_REGISTRO")).isEqualTo(1); noOrphans();
        } finally { pool.shutdownNow(); }
    }
    private void unchanged() {
        assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(1);
        assertThat(count("SOLICITUD_CERTIFICADO")).isEqualTo(4);
        assertThat(count("DEMO_RECEPCION_REGISTRO")).isZero(); noOrphans();
    }
    private void noOrphans() {
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO c WHERE NOT EXISTS
                (SELECT 1 FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s WHERE s.id_caso=c.id_caso)
                """, Long.class)).isZero();
    }
}
