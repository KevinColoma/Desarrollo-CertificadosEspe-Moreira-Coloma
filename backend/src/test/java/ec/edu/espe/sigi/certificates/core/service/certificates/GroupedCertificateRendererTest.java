/**
 * Archivo: GroupedCertificateRendererTest.java. Modulo: certificados.
 * Estados almacenados, escape y paginacion de contenido sintetico extenso en v5.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.DirectProject;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.OffsetDateTime;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class GroupedCertificateRendererTest {
    private final CertificatePreviewRenderer renderer = new CertificatePreviewRenderer();

    @ParameterizedTest
    @CsvSource({"EN_EJECUCION,En ejecución", "LIQUIDADO,Liquidado", "CERRADO,Cerrado",
            "EN_CIERRE,En cierre", "CREADO,Creado", "DADO_DE_BAJA,Dado de baja",
            "EN_PROCESO_DE_BAJA,En proceso de baja", "OTRO,Otro"})
    void usesTheStoredStatusWithoutDeducingItFromAbsentDates(String status, String label) {
        String html = renderer.renderGrouped(document(item("Proyecto sintético", status)));
        assertThat(html).contains("Estado del proyecto: " + label + ".").doesNotContain("(" + status + ")");
    }

    @Test void escapesItemContentAndDoesNotReinterpretEmbeddedTemplateTokens() {
        String html = renderer.renderGrouped(document(item("<script>{{pages}}</script> & prueba", "CERRADO")));
        assertThat(html).contains("&lt;script&gt;{{pages}}&lt;/script&gt; &amp; prueba").doesNotContain("<script>");
    }

    @Test void longContentFlowsAcrossPagesWithoutLosingTheNoticeOrLastItem() throws Exception {
        var first = item("Proyecto con contenido extenso " + "contenido sintético ".repeat(500), "EN_EJECUCION");
        var last = item("Último elemento de la selección", "CERRADO");
        byte[] bytes = new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES)
                .generateGroupedSnapshot(renderer.renderGrouped(document(first, last)));
        try (var pdf = Loader.loadPDF(bytes)) {
            assertThat(pdf.getNumberOfPages()).isGreaterThan(2);
            var stripper = new PDFTextStripper();
            assertThat(stripper.getText(pdf)).contains("Último elemento de la selección", "Estado del proyecto: Cerrado.")
                    .doesNotContain("(CERRADO)", "(EN_EJECUCION)");
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page); stripper.setEndPage(page);
                assertThat(stripper.getText(pdf)).contains("SIN VALIDEZ INSTITUCIONAL");
            }
        }
    }

    private static GroupedCertificateDocument document(ParticipationDetailResponseDTO... items) {
        return new GroupedCertificateDocument("SYNTHETIC-RENDERER", "Titular sintético",
                OffsetDateTime.parse("2026-12-12T10:00:00-05:00"), List.of(items));
    }
    private static ParticipationDetailResponseDTO item(String name, String status) {
        return new ParticipationDetailResponseDTO(1, "PROYECTO", name, "REGISTRADA", null, null, null,
                List.of(), new DirectProject(1, "SYNTHETIC", name, status, null, null, null, null), null, List.of());
    }
}
