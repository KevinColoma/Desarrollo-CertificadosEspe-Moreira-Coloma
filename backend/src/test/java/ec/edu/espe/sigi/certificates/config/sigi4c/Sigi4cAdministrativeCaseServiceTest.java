package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.*;
import ec.edu.espe.sigi.certificates.core.service.administration.*;
import ec.edu.espe.sigi.certificates.core.repository.administration.*;
import ec.edu.espe.sigi.certificates.core.exception.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import java.time.*;
import java.util.List;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cAdministrativeCaseServiceTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    private JdbcAdministrativeCaseRepository repository;
    private final Clock clock=Clock.fixed(Instant.parse("2026-12-06T15:00:00Z"),ZoneOffset.UTC);
    @BeforeEach void open() throws Exception {
        store=new Sigi4cHttpStore(); jdbc=new JdbcTemplate(store.owner);
        repository=new JdbcAdministrativeCaseRepository(store.owner);
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.CASO_ADMINISTRATIVO
                (id_caso,id_persona_solicitante,fecha_recepcion,estado,asunto,observacion)
                VALUES (12000,7701,TIMESTAMP '2026-01-01 09:00:00','RECIBIDO','Pedido','Tres solicitudes')
                """);
        for(long participation:List.of(8301L,8302L,8303L))
            jdbc.update("""
                    INSERT INTO SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                    (id_persona,id_participacion,id_caso,fecha_solicitud,estado)
                    VALUES (7701,?,12000,TIMESTAMP '2026-01-01 10:00:00','REGISTRADA')
                    """,participation);
    }
    @AfterEach void close() { store.close(); }
    private AdministrativeCaseAccess access(long actor,boolean director) {
        return new AdministrativeCaseAccess() {
            public Scope readScope() { return new Scope(actor,director); }
            public long requireAssigner() { if(!director) throw new AccessDeniedException("denied"); return actor; }
            public long requireAnalyst() { if(director) throw new AccessDeniedException("denied"); return actor; }
            public List<Analyst> eligibleAnalysts() { requireAssigner(); return List.of(new Analyst(7603,"Uno"),new Analyst(7604,"Dos")); }
        };
    }
    private AdministrativeCaseService service(long actor,boolean director,Clock time) {
        return new AdministrativeCaseService(repository,access(actor,director),new JdbcTransactionManager(store.owner),time);
    }
    private AdministrativeCaseService director() { return service(7602,true,clock); }
    private AdministrativeCaseService analyst(long id) { return service(id,false,Clock.offset(clock,Duration.ofMinutes(10))); }
    @Test void directorReadsCaseRequestsAndPertinentParticipationsAndAssignsWithoutChangingReception() {
        var before=director().detail(12000); assertThat(before.requests()).hasSize(3);
        assertThat(before.requests()).extracting(Request::participationId).containsExactly(8301L,8302L,8303L);
        assertThat(before.requests()).allMatch(item -> item.title()!=null && item.category()!=null);
        var after=director().assign(12000,7603L);
        assertThat(after.caseInfo().state()).isEqualTo("ASIGNADO");
        assertThat(after.caseInfo().analystId()).isEqualTo(7603);
        assertThat(after.caseInfo().assignerId()).isEqualTo(7602);
        assertThat(after.caseInfo().assignedAt()).isEqualTo(LocalDateTime.parse("2026-12-06T10:00:00"));
        assertThat(after.caseInfo().receivedAt()).isEqualTo(before.caseInfo().receivedAt());
        assertThat(after.requests()).isEqualTo(before.requests()); assertThat(after.caseInfo().startedAt()).isNull();
    }
    @Test void listsCountsHeadersRequestsAndOperationsAreAllScopedToTheAssignedPerson() {
        director().assign(12000,7603L); director().assign(9601,7604L);
        var one=analyst(7603); var two=analyst(7604);
        assertThat(one.list(0,20).totalElements()).isEqualTo(1);
        assertThat(one.list(0,20).content()).extracting(Case::caseId).containsExactly(12000L);
        assertThat(two.list(0,20).content()).extracting(Case::caseId).containsExactly(9601L);
        assertThat(two.list(1,1).content()).isEmpty();
        assertThat(two.list(1,1).totalElements()).isEqualTo(1);
        assertThatThrownBy(() -> two.detail(12000)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> two.start(12000)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(repository.detail(new AdministrativeCaseAccess.Scope(7604,false),12000)).isNull();
        assertThat(repository.lock(new AdministrativeCaseAccess.Scope(7604,false),12000)).isNull();
    }
    @Test void startingAttentionOnlyChangesTheCaseAndBackendStartDate() {
        var assigned=director().assign(12000,7603L); var started=analyst(7603).start(12000);
        assertThat(started.caseInfo().state()).isEqualTo("EN_REVISION");
        assertThat(started.caseInfo().startedAt()).isEqualTo(LocalDateTime.parse("2026-12-06T10:10:00"));
        assertThat(started.caseInfo().receivedAt()).isEqualTo(assigned.caseInfo().receivedAt());
        assertThat(started.caseInfo().assignedAt()).isEqualTo(assigned.caseInfo().assignedAt());
        assertThat(started.requests()).isEqualTo(assigned.requests());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.REVISION_ADMINISTRATIVA",Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.CERTIFICADO",Long.class)).isEqualTo(1);
    }
    @Test void exactReplaysNeverReplaceAssignmentOrStartDatesEvenWithALaterClock() {
        var assigned=director().assign(12000,7603L);
        var later=service(7602,true,Clock.offset(clock,Duration.ofDays(1)));
        assertThat(later.assign(12000,7603L)).isEqualTo(assigned);
        var started=analyst(7603).start(12000);
        assertThat(service(7603,false,Clock.offset(clock,Duration.ofDays(2))).start(12000)).isEqualTo(started);
        assertThat(later.assign(12000,7603L)).isEqualTo(started);
        assertThat(director().detail(12000)).isEqualTo(started);
    }
    @Test void incompatibleCommandsAndReassignmentAreControlledConflicts() {
        assertThatThrownBy(() -> analyst(7603).start(12000)).isInstanceOf(ResourceNotFoundException.class);
        director().assign(12000,7603L);
        assertThatThrownBy(() -> director().assign(12000,7604L)).isInstanceOf(AdministrativeCaseService.Conflict.class);
        jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET estado='CERRADO' WHERE id_caso=12000");
        assertThatThrownBy(() -> analyst(7603).start(12000)).isInstanceOf(AdministrativeCaseService.Conflict.class);
        assertThatThrownBy(() -> director().assign(12000,7603L)).isInstanceOf(AdministrativeCaseService.Conflict.class);
    }
    @Test void validatesEligibleAnalystAndPagination() {
        assertThatThrownBy(() -> director().assign(12000,7303L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> director().assign(12000,null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> director().list(-1,20)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> director().list(0,101)).isInstanceOf(BusinessException.class);
        assertThat(director().detail(12000).caseInfo().state()).isEqualTo("RECIBIDO");
    }
    @Test void revalidatesTheAnalystRoleInsideTheWriteTransactionEvenIfTheCatalogWasPreviouslyValid() {
        jdbc.update("DELETE FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7603");
        assertThatThrownBy(() -> director().assign(12000,7603L)).isInstanceOf(BusinessException.class);
        assertThat(director().detail(12000).caseInfo().analystId()).isNull();
        assertThat(director().detail(12000).caseInfo().state()).isEqualTo("RECIBIDO");
    }
    @Test void serviceRequiresDistinctReadAssignmentAndStartPermissions() {
        assertThatThrownBy(() -> analyst(7603).assign(12000,7603L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> director().start(12000)).isInstanceOf(AccessDeniedException.class);
        var denied=mock(AdministrativeCaseAccess.class); var repo=mock(AdministrativeCaseRepository.class);
        when(denied.readScope()).thenThrow(new AccessDeniedException("denied"));
        var service=new AdministrativeCaseService(repo,denied,new JdbcTransactionManager(store.owner),clock);
        assertThatThrownBy(() -> service.list(0,20)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.detail(12000)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repo);
    }
    @Test void assignmentRollsBackIfAnErrorOccursAfterItsUpdate() {
        var failing=spy(repository);
        doThrow(new IllegalStateException("forced read failure")).when(failing).detail(any(),eq(12000L));
        var service=new AdministrativeCaseService(failing,access(7602,true),new JdbcTransactionManager(store.owner),clock);
        assertThatThrownBy(() -> service.assign(12000,7603L)).isInstanceOf(IllegalStateException.class);
        var actual=director().detail(12000).caseInfo();
        assertThat(actual.state()).isEqualTo("RECIBIDO"); assertThat(actual.analystId()).isNull(); assertThat(actual.assignedAt()).isNull();
    }
    @Test void startRollsBackIfAnErrorOccursAfterItsUpdate() {
        var assigned=director().assign(12000,7603L);
        var failing=spy(repository);
        doThrow(new IllegalStateException("forced read failure")).when(failing).detail(any(),eq(12000L));
        var service=new AdministrativeCaseService(failing,access(7603,false),new JdbcTransactionManager(store.owner),clock);
        assertThatThrownBy(() -> service.start(12000)).isInstanceOf(IllegalStateException.class);
        assertThat(director().detail(12000)).isEqualTo(assigned);
    }
    @Test void concurrentContradictoryAssignmentsHaveOnlyOneWinner() throws Exception {
        var results=parallel(() -> assignOrConflict(7603),() -> assignOrConflict(7604));
        assertThat(results).containsExactlyInAnyOrder(true,false);
        var assigned=director().detail(12000).caseInfo();
        assertThat(assigned.analystId()).isIn(7603L,7604L); assertThat(assigned.assignerId()).isEqualTo(7602);
    }
    @Test void concurrentExactAssignmentReplaysReturnTheSameConfirmedDates() throws Exception {
        var results=parallel(() -> director().assign(12000,7603L),
                () -> service(7602,true,Clock.offset(clock,Duration.ofMinutes(1))).assign(12000,7603L));
        assertThat(results.get(0)).isEqualTo(results.get(1));
    }
    @Test void concurrentStartsReturnTheSameConfirmedDate() throws Exception {
        director().assign(12000,7603L);
        var results=parallel(() -> analyst(7603).start(12000),
                () -> service(7603,false,Clock.offset(clock,Duration.ofMinutes(20))).start(12000));
        assertThat(results.get(0)).isEqualTo(results.get(1));
    }
    private boolean assignOrConflict(long analystId) {
        try { director().assign(12000,analystId); return true; }
        catch(AdministrativeCaseService.Conflict expected) { return false; }
    }
    private <T> List<T> parallel(Callable<T> a,Callable<T> b) throws Exception {
        var pool=Executors.newFixedThreadPool(2); var gate=new CountDownLatch(1);
        try {
            var one=pool.submit(() -> { gate.await(); return a.call(); });
            var two=pool.submit(() -> { gate.await(); return b.call(); }); gate.countDown();
            return List.of(one.get(10,TimeUnit.SECONDS),two.get(10,TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }
}
