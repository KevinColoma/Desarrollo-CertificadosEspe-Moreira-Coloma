/**
 * Archivo: ExternalCertificatePdfContentTest.java. Modulo: certificados.
 * Contenido PDF externo desde H2 y composicion real, sin arrancar servicios HTTP.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcExternalReviewRepository;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalCertificatePdfService;
import ec.edu.espe.sigi.certificates.core.service.administration.ExternalReviewAccess;
import ec.edu.espe.sigi.certificates.core.service.certificates.CertificatePreviewRenderer;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.*;

class ExternalCertificatePdfContentTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    private JdbcExternalReviewRepository repository;
    private ExternalCertificatePdfService pdf;

    @BeforeEach void open() throws Exception {
        store = new Sigi4cHttpStore();
        new Sigi4cGroupedCertificateRepository(store.owner);
        jdbc = new JdbcTemplate(store.owner);
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.CASO_ADMINISTRATIVO
                (id_caso,id_persona_solicitante,id_analista,fecha_recepcion,estado)
                VALUES (12000,7701,7603,TIMESTAMP '2026-01-01 09:00:00','EN_REVISION')
                """);
        for (int index = 0; index < 3; index++) {
            long request = 10000 + index;
            jdbc.update("""
                    INSERT INTO SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                    (id_solicitud,id_persona,id_participacion,id_caso,fecha_solicitud,estado)
                    VALUES (?,7701,?,12000,TIMESTAMP '2026-01-01 09:00:00','EMITIDA')
                    """, request, 8301 + index);
            jdbc.update("""
                    INSERT INTO SIGI4C_OWNER.CERTIFICADO (id_solicitud,identificador,fecha_emision)
                    VALUES (?,?,TIMESTAMP '2026-12-13 09:00:00')
                    """, request, "SYNTHETIC-EXT-CONTENT-" + request);
        }
        repository = new JdbcExternalReviewRepository(store.owner);
        var access = new ExternalReviewAccess() {
            public long requireReviewer() { return 7603; }
            public long requireDownloader() { return 7603; }
        };
        // Misma fabrica que la descarga externa del host; no se prueba un motor alternativo.
        pdf = new Sigi4cDemoHost.TechnicalPdfConfiguration().externalPdfs(repository, store, access);
    }

    @AfterEach void close() { if (store != null) store.close(); }

    @ParameterizedTest
    @CsvSource({"EN_EJECUCION,En ejecución", "CERRADO,Cerrado", "LIQUIDADO,Liquidado",
            "EN_CIERRE,En cierre", "CREADO,Creado", "EN_PROCESO_DE_BAJA,En proceso de baja",
            "DADO_DE_BAJA,Dado de baja", "OTRO,Otro"})
    void directProjectPdfUsesExactlyTheStoredStatusDespiteTheDates(String status, String label) throws Exception {
        jdbc.update("""
                UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION
                SET estado=?,fecha_fin=DATE '2020-01-01',fecha_liquidacion=DATE '2020-02-01'
                WHERE id_proyecto=8801
                """, status);
        assertThat(text(10000)).contains("Andrés Esteban Sánchez Herrera", "Proyecto integral",
                "docente del departamento de Computación",
                "Estado del proyecto: " + label + ".",
                "SYNTHETIC-EXT-CONTENT-10000").doesNotContain("Andrea Belén Salazar Mora", "(" + status + ")");
        assertThat(jdbc.queryForObject("SELECT estado FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION WHERE id_proyecto=8801",
                String.class)).isEqualTo(status);
    }

    @Test void activityIncludesBothLinkedProjectsWithTheirIndependentStoredStates() throws Exception {
        jdbc.update("UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION SET estado='LIQUIDADO' WHERE id_proyecto=8801");
        assertThat(text(10002)).contains("Publicacion integral", "SYNTHETIC-DOI",
                "Proyectos vinculados:", "Proyecto integral", "Estado del proyecto: Liquidado",
                "Proyecto cerrado de demostracion", "Estado del proyecto: Cerrado")
                .doesNotContain("(LIQUIDADO)", "(CERRADO)");
    }

    @Test void activityWithoutProjectsDoesNotInventAProjectOrStatus() throws Exception {
        assertThat(text(10001)).contains("Libro integral sin proyecto", "SYNTHETIC-ISBN", "Sin proyectos vinculados.")
                .doesNotContain("Estado del proyecto:", "EN_EJECUCION", "CERRADO", "LIQUIDADO");
    }

    @Test void absentStatusIsNotInferredFromDates() throws Exception {
        jdbc.update("""
                UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION
                SET estado=NULL,fecha_fin=DATE '2020-01-01',fecha_liquidacion=DATE '2020-02-01'
                WHERE id_proyecto=8801
                """);
        assertThat(text(10000)).contains("Estado del proyecto: No registrado.")
                .doesNotContain("LIQUIDADO", "CERRADO", "EN_EJECUCION");
    }

    @Test void variantUsesTheExecutiveTableAndLeavesTheInternalV4RenderUntouched() {
        var source = repository.pdfSource(12000, 10000, 7603);
        var renderer = new CertificatePreviewRenderer();
        String original = renderer.render(source.metadata(), source.context());
        String external = renderer.renderExternal(source.metadata(), source.context());
        assertThat(original).contains("data-template-version=\"research-demo-v4\"").doesNotContain("Estado del proyecto:");
        assertThat(external).contains("data-template-version=\"research-demo-v6\"", "Se certifica que",
                        "Características", "Estado del proyecto: En ejecución.")
                .doesNotContain("Elemento 1 de 1");
    }

    private String text(long requestId) throws Exception {
        try (var document = Loader.loadPDF(pdf.generate(12000, requestId))) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(document.getSignatureDictionaries()).isEmpty();
            String text = new PDFTextStripper().getText(document).replaceAll("\\s+", " ");
            assertThat(text).contains("SIN VALIDEZ INSTITUCIONAL", "Firma por confirmar", "Página 1 de 1")
                    .doesNotContain("VISTA PREVIA");
            return text;
        }
    }
}
