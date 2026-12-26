/**
 * Archivo: GroupedCertificateV6LayoutTest.java. Modulo: certificados.
 * Verifica la tabla ejecutiva v6, firma adjunta en descarga y legibilidad con muchos registros.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.DirectProject;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateSigner;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GroupedCertificateV6LayoutTest {
    private final CertificatePreviewRenderer renderer = new CertificatePreviewRenderer();
    private final CertificatePdfGenerator generator =
            new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES);
    private final OffsetDateTime issuedAt = OffsetDateTime.parse("2026-12-25T10:00:00-05:00");
    private final CertificateSigner signer = new CertificateSigner(
            "Patricia Mónica Cevallos Núñez", "Director de Investigación", issuedAt);

    @Test void previewOmitsSignatureImageAndFinalIncludesTheSignatureAsset() throws Exception {
        var document = document(1);
        byte[] preview = generator.generateGroupedPreview(renderer.renderGroupedPreview(document));
        try (var pdf = Loader.loadPDF(preview)) {
            String text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("VISTA PREVIA", "Firma pendiente de adjuntar en la descarga",
                    "SIN VALIDEZ INSTITUCIONAL", "Se certifica que", "Características")
                    .doesNotContain("DOCUMENTO DE DEMOSTRACIÓN");
            assertThat(hasSignatureImage(pdf)).isFalse();
        }
        byte[] finalPdf = generator.generateGroupedSnapshot(renderer.renderGrouped(document));
        try (var pdf = Loader.loadPDF(finalPdf)) {
            String text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("DOCUMENTO DE DEMOSTRACIÓN", "Patricia Mónica Cevallos Núñez",
                    "Director de Investigación", "Fecha de firma: 25 de diciembre de 2026",
                    "Se certifica que", "docente del departamento de Computación",
                    "Total de registros: 1 (1 proyecto).")
                    .doesNotContain("VISTA PREVIA");
            assertThat(hasSignatureImage(pdf)).isTrue();
        }
    }

    @Test void rendersAnExecutiveTableWithReadableGeometryAndLongTextInsideThePage() throws Exception {
        var document = new GroupedCertificateDocument("SYNTHETIC-V6-LONG", "Carlos Alberto Andrade Vega",
                issuedAt, List.of(item(1, "Proyecto " + "X".repeat(160))), "Computación Aplicada y Sistemas Inteligentes",
                signer);
        byte[] bytes = generator.generateGroupedSnapshot(renderer.renderGrouped(document));
        try (var pdf = Loader.loadPDF(bytes)) {
            assertThat(pdf.getNumberOfPages()).isGreaterThanOrEqualTo(1);
            var stripper = new PDFTextStripper();
            String text = stripper.getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("Código del proyecto:", "Estado del proyecto: Cerrado.", "Se certifica que",
                    "Computación Aplicada y Sistemas");
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page); stripper.setEndPage(page);
                assertThat(stripper.getText(pdf)).contains("SIN VALIDEZ INSTITUCIONAL", "Página " + page);
            }
            var positions = new PositionedText();
            positions.getText(pdf);
            for (var line : positions.lines) {
                assertThat(line.left).isGreaterThan(20);
                assertThat(line.right).isLessThan(pdf.getPage(0).getMediaBox().getWidth() - 20);
                assertThat(line.bottom).isLessThan(pdf.getPage(0).getMediaBox().getHeight() - 8);
            }
            for (int i = 0; i < positions.lines.size(); i++) {
                var a = positions.lines.get(i);
                for (int j = i + 1; j < positions.lines.size(); j++) {
                    var b = positions.lines.get(j);
                    boolean overlaps = Math.min(a.right, b.right) - Math.max(a.left, b.left) > 1
                            && Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top) > 1;
                    assertThat(overlaps).as("Text overlap: %s / %s", a.text, b.text).isFalse();
                }
            }
        }
    }

    @Test void fiftyLongItemsFlowAcrossPagesAsOneTableWithoutLosingContentOrTheNotice() throws Exception {
        var items = new ArrayList<ParticipationDetailResponseDTO>();
        for (int i = 1; i <= 50; i++) items.add(item(i, "Registro sintético " + i + " " + "detalle ".repeat(8)));
        byte[] bytes = generator.generateGroupedSnapshot(renderer.renderGrouped(
                new GroupedCertificateDocument("SYNTHETIC-V6-50", "Carlos Alberto Andrade Vega", issuedAt, items,
                        "Computación", signer)));
        try (var pdf = Loader.loadPDF(bytes)) {
            assertThat(pdf.getNumberOfPages()).isGreaterThan(1);
            var stripper = new PDFTextStripper();
            String all = stripper.getText(pdf).replaceAll("\\s+", " ");
            assertThat(all).contains("Total de registros: 50", "Registro sintético 1", "Registro sintético 50",
                    "Patricia Mónica Cevallos Núñez");
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                stripper.setStartPage(page); stripper.setEndPage(page);
                assertThat(stripper.getText(pdf).replaceAll("\\s+", " "))
                        .contains("SIN VALIDEZ INSTITUCIONAL", "Página " + page + " de " + pdf.getNumberOfPages());
            }
        }
    }

    private GroupedCertificateDocument document(int count) {
        var items = new ArrayList<ParticipationDetailResponseDTO>();
        for (int i = 1; i <= count; i++) items.add(item(i, "Proyecto integral de demostración " + i));
        return new GroupedCertificateDocument("SYNTHETIC-V6", "Carlos Alberto Andrade Vega", issuedAt, items,
                "Computación", signer);
    }

    private static ParticipationDetailResponseDTO item(int id, String name) {
        return new ParticipationDetailResponseDTO(8100 + id, "PROYECTO", name, "REGISTRADA", null, null, null,
                List.of(new ParticipationDetailResponseDTO.Function("Coordinador", null)),
                new DirectProject(id, "SYNTHETIC-" + id, name, "CERRADO", null, null, null, null), null, List.of());
    }

    private static boolean hasSignatureImage(PDDocument pdf) throws Exception {
        for (var page : pdf.getPages()) {
            for (var name : page.getResources().getXObjectNames()) {
                var object = page.getResources().getXObject(name);
                if (object instanceof PDImageXObject image && image.getWidth() == 560 && image.getHeight() == 180) {
                    return true;
                }
            }
        }
        return false;
    }

    private record Line(String text, float left, float right, float top, float bottom) {}
    private static final class PositionedText extends PDFTextStripper {
        final List<Line> lines = new ArrayList<>();
        PositionedText() throws java.io.IOException { setSortByPosition(true); }
        @Override protected void writeString(String text, List<TextPosition> positions) throws java.io.IOException {
            if (!text.isBlank() && !positions.isEmpty()) {
                float left = Float.MAX_VALUE, right = 0, top = Float.MAX_VALUE, bottom = 0;
                for (var p : positions) {
                    left = Math.min(left, p.getXDirAdj());
                    right = Math.max(right, p.getXDirAdj() + p.getWidthDirAdj());
                    top = Math.min(top, p.getYDirAdj() - p.getHeightDir());
                    bottom = Math.max(bottom, p.getYDirAdj());
                }
                lines.add(new Line(text, left, right, top, bottom));
            }
            super.writeString(text, positions);
        }
    }
}
