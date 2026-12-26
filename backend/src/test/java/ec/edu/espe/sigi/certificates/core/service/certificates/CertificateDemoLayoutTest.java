/**
 * Archivo: CertificateDemoLayoutTest.java. Modulo: certificados.
 * Composicion de demostracion v3: categorias, ausencias, limites geometricos y firma vacia.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDPage;
import java.awt.geom.Point2D;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;

class CertificateDemoLayoutTest {
    private final CertificatePreviewRenderer renderer = new CertificatePreviewRenderer();
    private final CertificatePdfGenerator generator = new CertificatePdfGenerator(renderer, 1_048_576);
    private final CertificateDocumentMetadata metadata = new CertificateDocumentMetadata(10000, 8104, 10000,
            "SYNTHETIC-LAB-10000", OffsetDateTime.parse("2026-12-05T07:00:00.123456-05:00"),
            OffsetDateTime.parse("2026-12-05T07:00:01-05:00"));

    @ParameterizedTest @EnumSource(ParticipationCategory.class)
    void rendersEachCategoryOnA4WithOnlyTheThreeApprovedDemoImages(ParticipationCategory category) throws Exception {
        byte[] bytes = generator.generate(metadata, context(category, "Carlos Alberto Andrade Vega"));
        try (var pdf = Loader.loadPDF(bytes)) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            assertThat(pdf.getPage(0).getMediaBox().getWidth()).isCloseTo(PDRectangle.A4.getWidth(), within(1f));
            assertThat(new PDFTextStripper().getText(pdf)).contains("SIN VALIDEZ INSTITUCIONAL", "VISTA PREVIA",
                    "CERTIFICADO", "Carlos Alberto Andrade Vega", "No registrado", "Espacio reservado para firma", "SYNTHETIC-LAB-10000",
                    "Sangolquí, 5 de diciembre de 2026", "UNIDAD DE GESTIÓN DE LA INVESTIGACIÓN (UGI)");
            var sizes = new ArrayList<String>();
            for (var name : pdf.getPage(0).getResources().getXObjectNames()) {
                var object = pdf.getPage(0).getResources().getXObject(name);
                assertThat(object).isInstanceOf(PDImageXObject.class);
                var image = (PDImageXObject) object;
                sizes.add(image.getWidth() + "x" + image.getHeight());
            }
            assertThat(sizes).containsExactlyInAnyOrder("1164x300", "470x425", "1536x2172");
            var placements = new ImagePlacements(pdf.getPage(0));
            placements.processPage(pdf.getPage(0));
            assertThat(placements.images).hasSize(3);
            for (var image : placements.images) {
                // Redondeo subpixel del motor (<0,1%), no cambio de proporcion por CSS.
                assertThat(image.width() / image.height()).isCloseTo(image.sourceRatio(), withinPercentage(0.1));
            }
            var background = placements.images.stream().filter(image -> image.sourceWidth() == 1536).findFirst().orElseThrow();
            assertThat(background.x()).isCloseTo(0f, within(0.5f));
            assertThat(background.y()).isCloseTo(0f, within(0.5f));
            assertThat(background.width()).isCloseTo(PDRectangle.A4.getWidth(), within(0.5f));
            assertThat(background.height()).isCloseTo(PDRectangle.A4.getHeight(), within(0.5f));
            assertThat(pdf.getSignatureDictionaries()).isEmpty();
            assertThat(pdf.getPage(0).getAnnotations()).isEmpty();
            checkGeometry(pdf);
        }
        export(category.name() + ".pdf", bytes);
    }

    @Test void escapesDynamicRecipientAndNeverReinterpretsTokensOrMarkup() {
        var html = renderer.render(metadata, context(ParticipationCategory.LIBRO, "<script>\"&{{identifier}}</script>"));
        assertThat(html).contains("&lt;script&gt;&quot;&amp;{{identifier}}&lt;/script&gt;")
                .contains("data-template-version=\"research-demo-v4\"").doesNotContain("<script>", "href=")
                .doesNotContain("<img src=\"<script");
    }

    @Test void keepsTheExistingMetadataOnlyRendererAndGeneratorContract() throws Exception {
        assertThat(renderer.render(metadata)).contains("data-template-version=\"metadata-v1\"");
        try (var pdf = Loader.loadPDF(generator.generate(metadata))) {
            assertThat(new PDFTextStripper().getText(pdf)).contains("SIN VALIDEZ INSTITUCIONAL", "SYNTHETIC-LAB-10000");
        }
    }

    @ParameterizedTest @EnumSource(ParticipationCategory.class)
    void composesSpecificFactsAndPreservesTheParticipationPeriod(ParticipationCategory category) throws Exception {
        var baseline = context(category, "Carlos Alberto Andrade Vega").participation();
        CategoryDetails details = switch (category) {
            case LIBRO -> new BookDetails(9001, "ISBN-REFERENCIA", "Editorial académica", "Segunda", "es", null);
            case PUBLICACION -> new PublicationDetails(9002, "DOI-REFERENCIA", "Revista académica", null,
                    null, "Q2", 12L, "ISSN-REFERENCIA");
            case GRUPO -> new GroupDetails(9003, "GRUPO-REFERENCIA", "ACTIVO");
            case RED -> new NetworkDetails(9004, "NACIONAL", "ACTIVA");
            default -> null;
        };
        var p = new ParticipationDetailResponseDTO(8104, category.name(), "Título de investigación", "REGISTRADA",
                LocalDateTime.of(2026, 2, 3, 14, 5, 9), LocalDateTime.of(2026, 4, 5, 0, 0), null,
                List.of(new Function("Investigadora", null), new Function("Coordinadora", null)),
                baseline.directProject(),
                category == ParticipationCategory.PROYECTO ? null : new Activity(8901, "Título de investigación", null, details),
                List.of());
        byte[] bytes = generator.generate(metadata, new CertificatePreviewContext("Carlos Alberto Andrade Vega", p));
        try (var pdf = Loader.loadPDF(bytes)) {
            var text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
            assertThat(text).contains("Título de investigación", "Investigadora; Coordinadora",
                    "3 de febrero de 2026 a las 14:05:09", "5 de abril de 2026");
            switch (category) {
                case LIBRO -> assertThat(text).contains("el libro", "ISBN-REFERENCIA", "Editorial académica", "Segunda");
                case PUBLICACION -> assertThat(text).contains("la publicación", "DOI-REFERENCIA", "ISSN-REFERENCIA", "Q2");
                case GRUPO -> assertThat(text).contains("el grupo de investigación", "GRUPO-REFERENCIA");
                case RED -> assertThat(text).contains("la red de investigación", "NACIONAL");
                case PROYECTO -> assertThat(text).contains("el proyecto de investigación");
            }
            assertThat(text).doesNotContain("cédula", "horas acreditadas", "H2", "Laboratorio", "Escenario sintético");
            checkGeometry(pdf);
        }
    }

    @Test void refusesADifferentParticipationOrMismatchedSubtype() {
        var original = context(ParticipationCategory.LIBRO, "Carlos Alberto Andrade Vega").participation();
        var wrongId = new CertificateDocumentMetadata(10000, 9999, 10000, "SYNTHETIC-LAB-10000",
                metadata.requestedAt(), metadata.issuedAt());
        assertThatThrownBy(() -> generator.generate(wrongId, new CertificatePreviewContext("Carlos Alberto Andrade Vega", original)))
                .isInstanceOf(PdfGenerationException.class);
        var mismatched = new ParticipationDetailResponseDTO(8104, "RED", original.name(), "REGISTRADA", null, null,
                null, List.of(), null, original.activity(), List.of());
        assertThatThrownBy(() -> generator.generate(metadata, new CertificatePreviewContext("Carlos Alberto Andrade Vega", mismatched)))
                .isInstanceOf(PdfGenerationException.class);
    }

    @Test void wrapsLongAcademicNamesAndTitlesWithoutOverlappingTheSignature() throws Exception {
        var p = new ParticipationDetailResponseDTO(8104, "LIBRO",
                ("Investigación aplicada e innovación académica para el desarrollo sostenible ").repeat(3),
                "REGISTRADA", null, null, null,
                List.of(new Function("Autora e investigadora", null), new Function("Coordinadora académica", null)),
                null, new Activity(8901, "Título", null, new BookDetails(9001, "ISBN-REFERENCIA",
                "Editorial académica universitaria", null, null, null)), List.of());
        byte[] bytes = generator.generate(metadata, new CertificatePreviewContext(
                "Docente de demostración con nombres y apellidos extensos para verificar la distribución", p));
        try (var pdf = Loader.loadPDF(bytes)) { checkGeometry(pdf); }
        export("texto-extenso.pdf", bytes);
    }

    @Test void formatsTheCertificateDateNotTodayAndKeepsPlaceAndDateOnOneLine() throws Exception {
        var historicalDate = OffsetDateTime.parse("2024-02-29T23:15:09.123456-05:00");
        var m = new CertificateDocumentMetadata(10000, 8104, 10000, "SYNTHETIC-DATE",
                OffsetDateTime.parse("2024-02-28T10:00:00-05:00"), historicalDate);
        try (var pdf = Loader.loadPDF(generator.generate(m, context(ParticipationCategory.LIBRO, "Carlos Alberto Andrade Vega")))) {
            var positions = new PositionedText();
            positions.getText(pdf);
            assertThat(positions.lines.stream().filter(line -> line.text().contains("Sangolquí")).map(Line::text))
                    .containsExactly("Sangolquí, 29 de febrero de 2024");
            assertThat(m.issuedAt()).isEqualTo(historicalDate);
        }
    }

    // Posiciones reales del PDF, no solo conteo de paginas: limites, espacio de firma y pie.
    private static void checkGeometry(PDDocument pdf) throws Exception {
        assertThat(pdf.getNumberOfPages()).isEqualTo(1);
        var positions = new PositionedText();
        positions.getText(pdf);
        var page = pdf.getPage(0).getMediaBox();
        for (var line : positions.lines) {
            assertThat(line.top()).isGreaterThan(8);
            assertThat(line.left()).isGreaterThan(30);
            assertThat(line.right()).isLessThan(page.getWidth() - 30);
            assertThat(line.bottom()).isLessThan(page.getHeight() - 8);
        }
        var signature = positions.lines.stream().filter(line -> line.text().contains("Espacio reservado para firma")).findFirst().orElseThrow();
        var date = positions.lines.stream().filter(line -> line.text().contains("5 de diciembre de 2026")).findFirst().orElseThrow();
        var footer = positions.lines.stream().filter(line -> line.text().contains("VISTA PREVIA")).findFirst().orElseThrow();
        assertThat(signature.top() - date.bottom()).isGreaterThan(65); // espacio realmente vacio para firma
        assertThat(footer.top() - signature.bottom()).isGreaterThan(12);
        // Un texto extraible puede estar fuera del clip de impresion: comprobar tambien pixeles.
        var image = new PDFRenderer(pdf).renderImageWithDPI(0, 96);
        int ink = 0;
        for (int y = (int) (footer.top() * 96 / 72) - 3; y < (int) (footer.bottom() * 96 / 72) + 4; y++) {
            for (int x = (int) (footer.left() * 96 / 72); x < (int) (footer.right() * 96 / 72); x++) {
                if ((image.getRGB(x, y) & 0xffffff) < 0x404040) ink++;
            }
        }
        assertThat(ink).as("The demonstration notice must be visibly painted, not only extractable").isGreaterThan(50);
        for (int i = 0; i < positions.lines.size(); i++) {
            var a = positions.lines.get(i);
            for (int j = i + 1; j < positions.lines.size(); j++) {
                var b = positions.lines.get(j);
                boolean overlaps = Math.min(a.right(), b.right()) - Math.max(a.left(), b.left()) > 1
                        && Math.min(a.bottom(), b.bottom()) - Math.max(a.top(), b.top()) > 1;
                assertThat(overlaps).as("Text overlap: %s / %s", a.text(), b.text()).isFalse();
            }
        }
    }

    private record Line(String text, float left, float right, float top, float bottom) {}
    private record ImagePlacement(int sourceWidth, float sourceRatio, float x, float y, float width, float height) {}
    private static final class ImagePlacements extends PDFGraphicsStreamEngine {
        final List<ImagePlacement> images = new ArrayList<>();
        ImagePlacements(PDPage page) { super(page); }
        @Override public void drawImage(PDImage image) {
            var matrix = getGraphicsState().getCurrentTransformationMatrix();
            images.add(new ImagePlacement(image.getWidth(), (float) image.getWidth() / image.getHeight(),
                    matrix.getTranslateX(), matrix.getTranslateY(), matrix.getScalingFactorX(), matrix.getScalingFactorY()));
        }
        @Override public void appendRectangle(Point2D a, Point2D b, Point2D c, Point2D d) {}
        @Override public void clip(int rule) {}
        @Override public void moveTo(float x, float y) {}
        @Override public void lineTo(float x, float y) {}
        @Override public void curveTo(float a, float b, float c, float d, float e, float f) {}
        @Override public Point2D getCurrentPoint() { return new Point2D.Float(); }
        @Override public void closePath() {}
        @Override public void endPath() {}
        @Override public void strokePath() {}
        @Override public void fillPath(int rule) {}
        @Override public void fillAndStrokePath(int rule) {}
        @Override public void shadingFill(COSName name) {}
    }
    private static final class PositionedText extends PDFTextStripper {
        final List<Line> lines = new ArrayList<>();
        PositionedText() throws java.io.IOException { setSortByPosition(true); }
        @Override protected void writeString(String text, List<TextPosition> positions) throws java.io.IOException {
            if (!text.isBlank() && !positions.isEmpty()) {
                float left = Float.MAX_VALUE, right = 0, top = Float.MAX_VALUE, bottom = 0;
                for (var p : positions) {
                    left = Math.min(left, p.getXDirAdj()); right = Math.max(right, p.getXDirAdj() + p.getWidthDirAdj());
                    top = Math.min(top, p.getYDirAdj() - p.getHeightDir()); bottom = Math.max(bottom, p.getYDirAdj());
                }
                lines.add(new Line(text, left, right, top, bottom));
            }
            super.writeString(text, positions);
        }
    }

    private static void export(String filename, byte[] bytes) throws Exception {
        String evidence = System.getenv("SIGI_VISUAL_EVIDENCE");
        if (evidence != null) {
            Path directory = Path.of(evidence).toAbsolutePath().normalize();
            if (!directory.startsWith("/tmp/opencode")) throw new IllegalArgumentException("Invalid evidence directory.");
            Files.write(directory.resolve(filename), bytes);
        }
    }

    private CertificatePreviewContext context(ParticipationCategory category, String recipient) {
        boolean project = category == ParticipationCategory.PROYECTO;
        CategoryDetails details = switch (category) {
            case LIBRO -> new BookDetails(9001, null, null, null, null, null);
            case PUBLICACION -> new PublicationDetails(9002, null, null, null, null, null, null, null);
            case GRUPO -> new GroupDetails(9003, null, null);
            case RED -> new NetworkDetails(9004, null, null);
            default -> null;
        };
        var p = new ParticipationDetailResponseDTO(8104, category.name(), "Actividad sintética de prueba",
                "REGISTRADA", null, null, null, List.of(),
                project ? new DirectProject(8801, null, "Proyecto integral", "EN_EJECUCION", null, null, null, null) : null,
                project ? null : new Activity(8901, "Actividad sintética de prueba", null, details), List.of());
        return new CertificatePreviewContext(recipient, p);
    }
}
