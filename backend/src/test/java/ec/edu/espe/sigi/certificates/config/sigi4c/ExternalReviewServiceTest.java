package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.administration.ExternalReviewDTO.*;
import ec.edu.espe.sigi.certificates.core.repository.administration.*;
import ec.edu.espe.sigi.certificates.core.service.administration.*;
import ec.edu.espe.sigi.certificates.core.service.certificates.*;
import ec.edu.espe.sigi.certificates.core.exception.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

class ExternalReviewServiceTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    private JdbcExternalReviewRepository repository;
    private final Clock clock=Clock.fixed(Instant.parse("2026-12-06T16:00:00Z"),ZoneOffset.UTC);
    @BeforeEach void open() throws Exception {
        store=new Sigi4cHttpStore(); jdbc=new JdbcTemplate(store.owner); repository=new JdbcExternalReviewRepository(store.owner);
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.CASO_ADMINISTRATIVO
                (id_caso,id_persona_solicitante,id_analista,id_asignador,fecha_recepcion,fecha_asignacion,fecha_inicio_atencion,estado)
                VALUES (12000,7701,7603,7602,TIMESTAMP '2026-01-01 09:00:00',TIMESTAMP '2026-01-02 09:00:00',
                TIMESTAMP '2026-01-03 09:00:00','EN_REVISION')
                """);
        for(long participation:List.of(8301L,8302L,8303L))
            jdbc.update("""
                    INSERT INTO SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                    (id_persona,id_participacion,id_caso,fecha_solicitud,estado)
                    VALUES (7701,?,12000,TIMESTAMP '2026-01-01 09:00:00','REGISTRADA')
                    """,participation);
    }
    @AfterEach void close() { store.close(); }
    private ExternalReviewAccess access(long actor) {
        return new ExternalReviewAccess() {
            public long requireReviewer() { return actor; }
            public long requireDownloader() { return actor; }
        };
    }
    private ExternalReviewService service(ExternalReviewRepository repo,long actor) {
        return new ExternalReviewService(repo,new JdbcAdministrativeCaseRepository(store.owner),access(actor),
                new JdbcTransactionManager(store.owner),clock);
    }
    private ExternalReviewService service() { return service(repository,7603); }
    private ExternalCertificatePdfService pdf(long actor) {
        var generator=new CertificatePdfGenerator(new CertificatePreviewRenderer(),CertificatePdfGenerator.DEFAULT_MAX_BYTES);
        return new ExternalCertificatePdfService(repository,access(actor),new JdbcTransactionManager(store.owner),generator::generate);
    }
    @Test void resolvesTheThreeRequestsIndividuallyAndKeepsTheCaseInReview() {
        var issued=service().decide(12000,10000,new Decision(Resolution.EMITIR,"Revisión manual sintética"));
        var observed=service().decide(12000,10001,new Decision(Resolution.OBSERVAR,"Falta precisar información del libro"));
        var denied=service().decide(12000,10002,new Decision(Resolution.NO_EMITIR,"No corresponde emitir en este ensayo"));
        assertThat(issued.state()).isEqualTo("EMITIDA"); assertThat(issued.certificate()).isNotNull();
        assertThat(observed.state()).isEqualTo("OBSERVADA"); assertThat(observed.certificate()).isNull();
        assertThat(denied.state()).isEqualTo("DENEGADA"); assertThat(denied.certificate()).isNull();
        assertThat(observed.reviews().get(0).reason()).isEqualTo("Falta precisar información del libro");
        for(long id:List.of(10000L,10001L,10002L)) {
            var history=service().history(12000,id);
            assertThat(history.reviews()).hasSize(1);
            assertThat(history.reviews().get(0).analystId()).isEqualTo(7603);
            assertThat(history.reviews().get(0).reviewedAt()).isEqualTo(LocalDateTime.parse("2026-12-06T11:00:00"));
        }
        assertThat(jdbc.queryForObject("SELECT estado FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO WHERE id_caso=12000",String.class)).isEqualTo("EN_REVISION");
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(3); assertThat(count("CERTIFICADO")).isEqualTo(2);
    }
    @ParameterizedTest @EnumSource(Resolution.class)
    void identicalRetriesPreserveReviewIdDatesAndCertificate(Resolution resolution) {
        var input=new Decision(resolution,"Decisión manual");
        var first=service().decide(12000,10000,input);
        for(int i=0;i<3;i++) assertThat(service().decide(12000,10000,input)).isEqualTo(first);
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(1);
        assertThat(count("CERTIFICADO")).isEqualTo(resolution==Resolution.EMITIR ? 2 : 1);
    }
    @Test void observesOrDeniesOnlyWithReasonAndDoesNotImposeAReasonForIssuance() {
        for(var resolution:List.of(Resolution.OBSERVAR,Resolution.NO_EMITIR))
            assertThatThrownBy(() -> service().decide(12000,10000,new Decision(resolution,"  "))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service().decide(12000,10000,new Decision(Resolution.EMITIR,"x".repeat(1001))))
                .isInstanceOf(BusinessException.class);
        var first=service().decide(12000,10000,new Decision(Resolution.EMITIR,null));
        assertThat(service().decide(12000,10000,new Decision(Resolution.EMITIR," "))).isEqualTo(first);
    }
    @Test void doesNotAllowChangingAConfirmedDecisionOrASecondReviewOfAnObservedRequest() {
        var first=service().decide(12000,10000,new Decision(Resolution.OBSERVAR,"Motivo original"));
        for(var decision:List.of(new Decision(Resolution.OBSERVAR,"Otro motivo"),new Decision(Resolution.EMITIR,"Corregido"),
                new Decision(Resolution.NO_EMITIR,"Nuevo motivo")))
            assertThatThrownBy(() -> service().decide(12000,10000,decision)).isInstanceOf(ExternalReviewService.Conflict.class);
        assertThat(service().history(12000,10000)).isEqualTo(first); assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(1);
    }
    @Test void rejectsWrongCaseAnalystInternalRequestAndCaseNotInReview() {
        assertThatThrownBy(() -> service(repository,7604).history(12000,10000)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service(repository,7604).decide(12000,10000,new Decision(Resolution.EMITIR,null))).isInstanceOf(ResourceNotFoundException.class);
        for(long wrongRequest:List.of(9102L,9103L))
            assertThatThrownBy(() -> service().decide(12000,wrongRequest,new Decision(Resolution.EMITIR,null))).isInstanceOf(ResourceNotFoundException.class);
        jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET id_analista=7603,estado='EN_REVISION' WHERE id_caso=9601");
        assertThatThrownBy(() -> service().decide(9601,10000,new Decision(Resolution.EMITIR,null))).isInstanceOf(ResourceNotFoundException.class);
        jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET estado='ASIGNADO' WHERE id_caso=12000");
        assertThatThrownBy(() -> service().decide(12000,10000,new Decision(Resolution.EMITIR,null))).isInstanceOf(ExternalReviewService.Conflict.class);
        assertThat(count("REVISION_ADMINISTRATIVA")).isZero();
    }
    @Test void rollsBackReviewApprovalAndCertificateIfAnErrorOccursAfterCertificateInsert() {
        var failing=spy(repository);
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("forced post-insert error"); })
                .when(failing).insertCertificate(anyLong(),anyString(),any());
        assertThatThrownBy(() -> service(failing,7603).decide(12000,10000,new Decision(Resolution.EMITIR,null)))
                .isInstanceOf(IllegalStateException.class);
        unchanged();
        assertThat(service().decide(12000,10000,new Decision(Resolution.EMITIR,null)).state()).isEqualTo("EMITIDA");
    }
    @Test void favorableTransitionUsesApprovedInsideTransactionAndRollsBackFinalTransitionFailure() {
        var failing=spy(repository);
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("forced final transition error"); })
                .when(failing).transition(12000,10000,7603,"APROBADA","EMITIDA");
        assertThatThrownBy(() -> service(failing,7603).decide(12000,10000,new Decision(Resolution.EMITIR,null)))
                .isInstanceOf(IllegalStateException.class);
        verify(failing).transition(12000,10000,7603,"REGISTRADA","APROBADA");
        unchanged();
    }
    @Test void technicalDownloadFailureNeverChangesOrRepeatsTheConfirmedEmission() {
        var input=new Decision(Resolution.EMITIR,"Ensayo");
        var first=service().decide(12000,10000,input);
        var broken=new ExternalCertificatePdfService(repository,access(7603),new JdbcTransactionManager(store.owner),
                (metadata,context) -> { throw new PdfGenerationException(); });
        assertThatThrownBy(() -> broken.generate(12000,10000)).isInstanceOf(PdfGenerationException.class);
        assertThat(service().history(12000,10000)).isEqualTo(first);
        assertThat(service().decide(12000,10000,input)).isEqualTo(first);
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(1); assertThat(count("CERTIFICADO")).isEqualTo(2);
    }
    @Test void rendersExistingV4ForTheExternalApplicantNotTheAnalyst() throws Exception {
        service().decide(12000,10000,new Decision(Resolution.EMITIR,null));
        byte[] bytes=pdf(7603).generate(12000,10000);
        try(var document=Loader.loadPDF(bytes)) {
            String text=new PDFTextStripper().getText(document);
            assertThat(text).contains("Andrés Esteban Sánchez Herrera","Proyecto integral","SYNTHETIC-EXT-LAB-10000")
                    .doesNotContain("Andrea Belén Salazar Mora");
        }
        assertThat(bytes.length).isLessThanOrEqualTo(CertificatePdfGenerator.DEFAULT_MAX_BYTES);
    }
    @Test void observedDeniedOrForeignRequestsHaveNoPdf() {
        service().decide(12000,10001,new Decision(Resolution.OBSERVAR,"Faltan datos"));
        service().decide(12000,10002,new Decision(Resolution.NO_EMITIR,"Motivo manual"));
        for(long request:List.of(10001L,10002L))
            assertThatThrownBy(() -> pdf(7603).generate(12000,request)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> pdf(7604).generate(12000,10000)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> pdf(7603).generate(12000,9101)).isInstanceOf(ResourceNotFoundException.class);
    }
    @Test void requiresReviewAndDownloadCapabilitiesBeforeReadingAnyRepository() {
        var access=mock(ExternalReviewAccess.class); var repo=mock(ExternalReviewRepository.class);
        when(access.requireReviewer()).thenThrow(new AccessDeniedException("denied"));
        when(access.requireDownloader()).thenThrow(new AccessDeniedException("denied"));
        var service=new ExternalReviewService(repo,new JdbcAdministrativeCaseRepository(store.owner),access,new JdbcTransactionManager(store.owner),clock);
        assertThatThrownBy(() -> service.history(12000,10000)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.decide(12000,10000,new Decision(Resolution.EMITIR,null))).isInstanceOf(AccessDeniedException.class);
        var pdf=new ExternalCertificatePdfService(repo,access,new JdbcTransactionManager(store.owner),(m,c)->new byte[0]);
        assertThatThrownBy(() -> pdf.generate(12000,10000)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repo);
    }
    @Test void concurrentIdenticalDecisionsCreateExactlyOneReviewAndCertificate() throws Exception {
        var results=parallel(() -> service().decide(12000,10000,new Decision(Resolution.EMITIR,"Ensayo")),
                () -> service().decide(12000,10000,new Decision(Resolution.EMITIR,"Ensayo")));
        assertThat(results.get(0)).isEqualTo(results.get(1));
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(1); assertThat(count("CERTIFICADO")).isEqualTo(2);
    }
    @Test void concurrentIncompatibleDecisionsHaveOneWinnerAndConsistentHistoryStateAndCertificate() throws Exception {
        var results=parallel(() -> decideOrConflict(Resolution.EMITIR),() -> decideOrConflict(Resolution.NO_EMITIR));
        assertThat(results).containsExactlyInAnyOrder(true,false);
        var history=service().history(12000,10000);
        assertThat(history.reviews()).hasSize(1);
        assertThat(history.certificate()!=null).isEqualTo("EMITIDA".equals(history.state()));
        assertThat(count("REVISION_ADMINISTRATIVA")).isEqualTo(1);
    }
    private boolean decideOrConflict(Resolution resolution) {
        try { service().decide(12000,10000,new Decision(resolution,"Ensayo")); return true; }
        catch(ExternalReviewService.Conflict expected) { return false; }
    }
    private <T> List<T> parallel(Callable<T> a,Callable<T> b) throws Exception {
        var pool=Executors.newFixedThreadPool(2); var gate=new CountDownLatch(1);
        try {
            var one=pool.submit(() -> { gate.await(); return a.call(); });
            var two=pool.submit(() -> { gate.await(); return b.call(); }); gate.countDown();
            return List.of(one.get(15,TimeUnit.SECONDS),two.get(15,TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }
    private long count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER."+table,Long.class); }
    private void unchanged() {
        assertThat(service().history(12000,10000).state()).isEqualTo("REGISTRADA");
        assertThat(count("REVISION_ADMINISTRATIVA")).isZero(); assertThat(count("CERTIFICADO")).isEqualTo(1);
    }
}
