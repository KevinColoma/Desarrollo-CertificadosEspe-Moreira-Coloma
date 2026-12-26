package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.repository.administration.*;
import ec.edu.espe.sigi.certificates.core.service.administration.*;
import ec.edu.espe.sigi.certificates.core.service.certificates.*;
import ec.edu.espe.sigi.certificates.core.exception.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.security.access.AccessDeniedException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdministrativeFollowupServiceTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    private JdbcExternalReviewRepository reviews;
    private JdbcAdministrativeCaseRepository cases;
    private JdbcAdministrativeFollowupRepository repository;
    private Review observed;
    private final Clock clock=Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"),ZoneOffset.UTC);
    private ExternalReviewAccess reviewAccess(long actor) { return new ExternalReviewAccess() {
        public long requireReviewer() { return actor; } public long requireDownloader() { return actor; }
    }; }
    private AdministrativeFollowupAccess access(long closer) { return new AdministrativeFollowupAccess() {
        public long requireClarifier() { return 7602; } public long requireCloser() { return closer; }
    }; }
    @BeforeEach void open() throws Exception {
        store=new Sigi4cHttpStore(); jdbc=new JdbcTemplate(store.owner);
        reviews=new JdbcExternalReviewRepository(store.owner); cases=new JdbcAdministrativeCaseRepository(store.owner);
        repository=new JdbcAdministrativeFollowupRepository(store.owner);
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.CASO_ADMINISTRATIVO
                (id_caso,id_persona_solicitante,id_analista,id_asignador,fecha_recepcion,fecha_asignacion,fecha_inicio_atencion,estado)
                VALUES (12000,7701,7603,7602,TIMESTAMP '2026-01-01 09:00:00',TIMESTAMP '2026-01-02 09:00:00',
                TIMESTAMP '2026-01-03 09:00:00','EN_REVISION')
                """);
        for(long participation:List.of(8301L,8302L,8303L)) jdbc.update("""
                INSERT INTO SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                (id_persona,id_participacion,id_caso,fecha_solicitud,estado,observacion)
                VALUES (7701,?,12000,TIMESTAMP '2026-01-01 09:00:00','REGISTRADA','Observación previa')
                """,participation);
        var initial=new ExternalReviewService(reviews,cases,reviewAccess(7603),new JdbcTransactionManager(store.owner),clock);
        initial.decide(12000,10000,new Decision(Resolution.EMITIR,null));
        observed=initial.decide(12000,10001,new Decision(Resolution.OBSERVAR,"Motivo original del libro")).reviews().get(0);
        initial.decide(12000,10002,new Decision(Resolution.NO_EMITIR,"Decisión manual"));
    }
    @AfterEach void close() { store.close(); }
    private ExternalReviewService review() {
        return new ExternalReviewService(reviews,cases,reviewAccess(7603),new JdbcTransactionManager(store.owner),Clock.offset(clock,Duration.ofHours(1)));
    }
    private AdministrativeFollowupService service() { return service(cases,repository,7603); }
    private AdministrativeFollowupService service(AdministrativeCaseRepository cases,AdministrativeFollowupRepository repository,long actor) {
        return new AdministrativeFollowupService(cases,reviews,repository,access(actor),new JdbcTransactionManager(store.owner),Clock.offset(clock,Duration.ofHours(1)));
    }
    private ClarificationInput input() { return new ClarificationInput(observed.reviewId(),"CORREO-ACL-1","Se precisan los datos bibliográficos."); }
    private History second() {
        service().clarify(12000,10001,UUID.randomUUID(),input());
        return review().decide(12000,10001,new Decision(Resolution.EMITIR,"Segunda revisión manual",observed.reviewId()));
    }
    @Test void appendsClarificationPreservesOriginalObservationAndReviewAndReopensOnlyTheBook() {
        var result=service().clarify(12000,10001,UUID.randomUUID(),input());
        assertThat(result.state()).isEqualTo("EN_REVISION");
        assertThat(result.clarification().recordedBy()).isEqualTo(7602);
        assertThat(result.clarification().reference()).isEqualTo("CORREO-ACL-1");
        assertThat(result.clarification().recordedAt()).isEqualTo(LocalDateTime.parse("2026-12-07T11:00:00"));
        assertThat(repository.observation(10001)).startsWith("Observación previa\n").contains(input().reference(),input().summary());
        assertThat(review().history(12000,10001).reviews()).containsExactly(observed);
        assertThat(count("SOLICITUD_CERTIFICADO")).isEqualTo(7);
        assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(2);
    }
    @Test void completesSecondReviewAndExplicitCloseWithFourReviewsTwoOwnCertificatesAndBothPdfsAvailable() throws Exception {
        var before=cases.detail(new AdministrativeCaseAccess.Scope(7603,false),12000).caseInfo();
        var issued=second();
        assertThat(issued.state()).isEqualTo("EMITIDA"); assertThat(issued.reviews()).hasSize(2);
        assertThat(issued.reviews().get(0)).isEqualTo(observed);
        assertThat(issued.reviews()).extracting(Review::resolution).containsExactly(Resolution.OBSERVAR,Resolution.EMITIR);
        assertThat(cases.detail(new AdministrativeCaseAccess.Scope(7603,false),12000).caseInfo().state()).isEqualTo("EN_REVISION");
        var closed=service().close(12000).caseInfo();
        assertThat(closed.state()).isEqualTo("CERRADO"); assertThat(closed.closedAt()).isNotNull();
        assertThat(closed.receivedAt()).isEqualTo(before.receivedAt());
        assertThat(closed.assignedAt()).isEqualTo(before.assignedAt()); assertThat(closed.startedAt()).isEqualTo(before.startedAt());
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(4); assertThat(count("CERTIFICADO")).isEqualTo(3); // + certificado interno del fixture.
        var generator=new CertificatePdfGenerator(new CertificatePreviewRenderer(),CertificatePdfGenerator.DEFAULT_MAX_BYTES);
        var pdf=new ExternalCertificatePdfService(reviews,reviewAccess(7603),new JdbcTransactionManager(store.owner),generator::generate);
        for(long id:List.of(10000L,10001L)) try(var document=Loader.loadPDF(pdf.generate(12000,id))) {
            String text=new PDFTextStripper().getText(document).replaceAll("\\s+"," ");
            assertThat(text).contains("Andrés Esteban Sánchez Herrera").doesNotContain("Andrea Belén Salazar Mora");
            if(id==10001) assertThat(text).contains("Libro integral sin proyecto","SYNTHETIC-ISBN");
        }
        assertThat(review().history(12000,10001)).isEqualTo(issued);
        assertThatThrownBy(() -> review().decide(12000,10001,new Decision(Resolution.EMITIR,"Segunda revisión manual",observed.reviewId())))
                .isInstanceOf(ExternalReviewService.Conflict.class);
        assertThatThrownBy(() -> service().clarify(12000,10001,UUID.randomUUID(),input())).isInstanceOf(AdministrativeFollowupService.Conflict.class);
    }
    @Test void exactClarificationAndCloseReplaysPreserveDatesAndDoNotInsertAgain() {
        var key=UUID.randomUUID(); var first=service().clarify(12000,10001,key,input());
        assertThat(service().clarify(12000,10001,key,input())).isEqualTo(first);
        assertThat(count("DEMO_ACLARACION_REGISTRO")).isEqualTo(1);
        review().decide(12000,10001,new Decision(Resolution.EMITIR,null,observed.reviewId()));
        var closed=service().close(12000);
        var later=new AdministrativeFollowupService(cases,reviews,repository,access(7603),
                new JdbcTransactionManager(store.owner),Clock.offset(clock,Duration.ofDays(1)));
        assertThat(later.close(12000)).isEqualTo(closed);
        assertThat(service().clarify(12000,10001,key,input()).clarification()).isEqualTo(first.clarification());
    }
    @Test void staleFirstDecisionRetryDoesNotBecomeASecondDecisionAndMissingOrWrongVersionCannotEmit() {
        service().clarify(12000,10001,UUID.randomUUID(),input());
        assertThat(review().decide(12000,10001,new Decision(Resolution.OBSERVAR,observed.reason())).state()).isEqualTo("EN_REVISION");
        for(var decision:List.of(new Decision(Resolution.EMITIR,null),new Decision(Resolution.EMITIR,null,observed.reviewId()+1)))
            assertThatThrownBy(() -> review().decide(12000,10001,decision)).isInstanceOf(ExternalReviewService.Conflict.class);
        var second=review().decide(12000,10001,new Decision(Resolution.EMITIR,null,observed.reviewId()));
        assertThat(review().decide(12000,10001,new Decision(Resolution.EMITIR,null,observed.reviewId()))).isEqualTo(second);
        assertThat(review().decide(12000,10001,new Decision(Resolution.OBSERVAR,observed.reason())).state()).isEqualTo("EMITIDA");
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(4);
    }
    @Test void rejectsContradictoryRetriesWrongRequestAndReopeningDeniedRequests() {
        var key=UUID.randomUUID(); service().clarify(12000,10001,key,input());
        assertThatThrownBy(() -> service().clarify(12000,10001,key,new ClarificationInput(observed.reviewId(),"OTRO","Cambio")))
                .isInstanceOf(AdministrativeFollowupService.Conflict.class);
        assertThatThrownBy(() -> service().clarify(12000,10001,UUID.randomUUID(),input())).isInstanceOf(AdministrativeFollowupService.Conflict.class);
        assertThatThrownBy(() -> service().clarify(12000,10002,UUID.randomUUID(),input())).isInstanceOf(AdministrativeFollowupService.Conflict.class);
        assertThatThrownBy(() -> service().clarify(12000,9102,UUID.randomUUID(),input())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service().clarify(9601,10001,UUID.randomUUID(),input())).isInstanceOf(ResourceNotFoundException.class);
    }
    @Test void neverTruncatesOrReplacesAnObservationThatDoesNotFit() {
        String original="x".repeat(990);
        jdbc.update("UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET observacion=? WHERE id_solicitud=10001",original);
        assertThatThrownBy(() -> service().clarify(12000,10001,UUID.randomUUID(),input())).isInstanceOf(BusinessException.class);
        assertThat(repository.observation(10001)).isEqualTo(original);
        assertThat(count("DEMO_ACLARACION_REGISTRO")).isZero();
        assertThat(review().history(12000,10001).state()).isEqualTo("OBSERVADA");
    }
    @Test void clarificationAndCloseRollbackOnIntermediateErrors() {
        var failing=spy(repository);
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("forced reopen failure"); })
                .when(failing).reopen(anyLong(),anyLong(),anyString());
        assertThatThrownBy(() -> service(cases,failing,7603).clarify(12000,10001,UUID.randomUUID(),input())).isInstanceOf(IllegalStateException.class);
        assertThat(repository.observation(10001)).isEqualTo("Observación previa");
        assertThat(count("DEMO_ACLARACION_REGISTRO")).isZero();
        assertThat(review().history(12000,10001).state()).isEqualTo("OBSERVADA");
        second();
        var failingCases=spy(cases);
        doThrow(new IllegalStateException("forced close response failure")).when(failingCases).detail(any(),eq(12000L));
        assertThatThrownBy(() -> service(failingCases,repository,7603).close(12000)).isInstanceOf(IllegalStateException.class);
        assertThat(repository.closedAt(12000)).isNull();
        assertThat(cases.detail(new AdministrativeCaseAccess.Scope(7603,false),12000).caseInfo().state()).isEqualTo("EN_REVISION");
    }
    @ParameterizedTest @ValueSource(strings={"REGISTRADA","EN_REVISION","OBSERVADA","APROBADA"})
    void refusesClosureWithAnyPendingRequest(String state) {
        jdbc.update("UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado=? WHERE id_solicitud=10001",state);
        assertThatThrownBy(() -> service().close(12000)).isInstanceOf(AdministrativeFollowupService.Conflict.class);
        assertThat(repository.closedAt(12000)).isNull();
    }
    @Test void validatesCertificatesAndAllRelationsWithoutDroppingIncoherentRows() {
        second();
        var invalid=spy(repository);
        when(invalid.lockClosureRequests(12000,7603)).thenReturn(List.of(
                new AdministrativeFollowupRepository.ClosureRequest(10001,"EMITIDA",7701,7101L,1)));
        assertThatThrownBy(() -> service(cases,invalid,7603).close(12000)).isInstanceOf(AdministrativeFollowupService.Conflict.class);
        jdbc.update("DELETE FROM SIGI4C_OWNER.CERTIFICADO WHERE id_solicitud=10001");
        assertThatThrownBy(() -> service().close(12000)).isInstanceOf(AdministrativeFollowupService.Conflict.class);
        jdbc.update("UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado='DENEGADA' WHERE id_solicitud=10001");
        jdbc.update("INSERT INTO SIGI4C_OWNER.CERTIFICADO (id_solicitud,identificador,fecha_emision) VALUES (10002,'WRONG-STATE-CERT',CURRENT_TIMESTAMP)");
        assertThatThrownBy(() -> service().close(12000)).isInstanceOf(AdministrativeFollowupService.Conflict.class);
    }
    @Test void recognizesClosedWithoutEmissionAndRejectsEmptyCasesAndUnassignedAnalyst() {
        jdbc.update("UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado='CERRADA_SIN_EMISION' WHERE id_solicitud=10001");
        assertThatThrownBy(() -> service(cases,repository,7604).close(12000)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(service().close(12000).caseInfo().state()).isEqualTo("CERRADO");
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.CASO_ADMINISTRATIVO
                (id_caso,id_persona_solicitante,id_analista,fecha_recepcion,estado)
                VALUES (12001,7701,7603,CURRENT_TIMESTAMP,'EN_REVISION')
                """);
        assertThatThrownBy(() -> service().close(12001)).isInstanceOf(AdministrativeFollowupService.Conflict.class);
    }
    @Test void checksCapabilitiesBeforeAnyReadOrWrite() {
        var denied=mock(AdministrativeFollowupAccess.class);
        when(denied.requireClarifier()).thenThrow(new AccessDeniedException("denied"));
        when(denied.requireCloser()).thenThrow(new AccessDeniedException("denied"));
        var repo=mock(AdministrativeFollowupRepository.class);
        var service=new AdministrativeFollowupService(cases,reviews,repo,denied,new JdbcTransactionManager(store.owner),clock);
        assertThatThrownBy(() -> service.clarification(12000,10001)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.clarify(12000,10001,UUID.randomUUID(),input())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.close(12000)).isInstanceOf(AccessDeniedException.class); verifyNoInteractions(repo);
    }
    @Test void concurrentClarificationAndSecondReviewReplaysDoNotDuplicateEventsOrCertificate() throws Exception {
        var key=UUID.randomUUID();
        var clarifications=parallel(() -> service().clarify(12000,10001,key,input()),() -> service().clarify(12000,10001,key,input()));
        assertThat(clarifications.get(0)).isEqualTo(clarifications.get(1));
        var decision=new Decision(Resolution.EMITIR,"Segunda revisión",observed.reviewId());
        var decisions=parallel(() -> review().decide(12000,10001,decision),() -> review().decide(12000,10001,decision));
        assertThat(decisions.get(0)).isEqualTo(decisions.get(1));
        assertThat(count("DEMO_ACLARACION_REGISTRO")).isEqualTo(1);
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(4); assertThat(count("CERTIFICADO")).isEqualTo(3);
        var closures=parallel(() -> service().close(12000),() -> service().close(12000));
        assertThat(closures.get(0)).isEqualTo(closures.get(1));
    }
    @Test void closureConcurrentWithSecondReviewNeverClosesPendingWorkOrLosesTheReview() throws Exception {
        service().clarify(12000,10001,UUID.randomUUID(),input());
        parallel(() -> { review().decide(12000,10001,new Decision(Resolution.EMITIR,null,observed.reviewId())); return true; },
                () -> { try { service().close(12000); return true; } catch(AdministrativeFollowupService.Conflict expected) { return false; } });
        assertThat(review().history(12000,10001).reviews()).hasSize(2);
        assertThat(service().close(12000).caseInfo().state()).isEqualTo("CERRADO");
    }
    @Test void contradictoryClarificationsAndSecondDecisionsCannotBothWin() throws Exception {
        Callable<Boolean> clarification=() -> {
            try { service().clarify(12000,10001,UUID.randomUUID(),input()); return true; }
            catch(AdministrativeFollowupService.Conflict expected) { return false; }
        };
        assertThat(parallel(clarification,clarification)).containsExactlyInAnyOrder(true,false);
        var results=parallel(() -> secondOrConflict(Resolution.EMITIR),() -> secondOrConflict(Resolution.NO_EMITIR));
        assertThat(results).containsExactlyInAnyOrder(true,false);
        var history=review().history(12000,10001);
        assertThat(history.reviews()).hasSize(2);
        assertThat(history.certificate()!=null).isEqualTo(history.state().equals("EMITIDA"));
        assertThat(count("DEMO_ACLARACION_REGISTRO")).isEqualTo(1);
    }
    @Test void secondReviewRollbackPreservesTheClarificationAndOriginalObservationForRetry() {
        service().clarify(12000,10001,UUID.randomUUID(),input());
        var failing=spy(reviews);
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("forced second issuance failure"); })
                .when(failing).insertCertificate(anyLong(),anyString(),any());
        var service=new ExternalReviewService(failing,cases,reviewAccess(7603),new JdbcTransactionManager(store.owner),clock);
        assertThatThrownBy(() -> service.decide(12000,10001,new Decision(Resolution.EMITIR,null,observed.reviewId())))
                .isInstanceOf(IllegalStateException.class);
        var history=review().history(12000,10001);
        assertThat(history.state()).isEqualTo("EN_REVISION");
        assertThat(history.reviews()).containsExactly(observed); assertThat(history.clarification()).isNotNull();
        assertThat(history.certificate()).isNull(); assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(3);
        assertThat(review().decide(12000,10001,new Decision(Resolution.EMITIR,null,observed.reviewId())).reviews()).hasSize(2);
    }
    private boolean secondOrConflict(Resolution resolution) {
        try { review().decide(12000,10001,new Decision(resolution,"Segunda revisión",observed.reviewId())); return true; }
        catch(ExternalReviewService.Conflict expected) { return false; }
    }
    private <T> List<T> parallel(Callable<T> a,Callable<T> b) throws Exception {
        var pool=Executors.newFixedThreadPool(2); var gate=new CountDownLatch(1);
        try {
            var one=pool.submit(() -> { gate.await(); return a.call(); }); var two=pool.submit(() -> { gate.await(); return b.call(); });
            gate.countDown(); return List.of(one.get(15,TimeUnit.SECONDS),two.get(15,TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }
    private long count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER."+table,Long.class); }
}
