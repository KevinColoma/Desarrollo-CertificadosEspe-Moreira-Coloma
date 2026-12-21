/**
 * Archivo: CertificatePdfGeneratorTest.java. Modulo: certificados.
 * Verifica bytes PDF, A4, texto, escape, limites y errores sin navegador o persistencia.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CertificatePdfGeneratorTest {
    private final CertificatePreviewRenderer renderer = new CertificatePreviewRenderer();
    private final CertificatePdfGenerator generator = new CertificatePdfGenerator(renderer, 1_048_576);

    @Test
    void createsA4PdfInMemoryWithExactSyntheticMetadataAndAnEmbeddedFont() throws Exception {
        byte[] bytes = generator.generate(metadata("SYNTHETIC-6A-CERT"));
        assertThat(bytes).hasSizeBetween(512, 1_048_576).startsWith("%PDF-".getBytes());
        try (var pdf = Loader.loadPDF(bytes)) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            assertThat(pdf.getPage(0).getMediaBox().getWidth()).isCloseTo(PDRectangle.A4.getWidth(), within(1f));
            assertThat(pdf.getPage(0).getMediaBox().getHeight()).isCloseTo(PDRectangle.A4.getHeight(), within(1f));
            assertThat(new PDFTextStripper().getText(pdf)).contains("SYNTHETIC-6A-CERT", "9101", "8101", "9501",
                    "2026-01-02T10:00:00.123456-05:00", "2026-01-03T12:00:00-05:00",
                    "SIN VALIDEZ INSTITUCIONAL", "Sin firma");
            assertThat(pdf.getDocumentCatalog().getOpenAction()).isNull();
            assertThat(pdf.getDocumentCatalog().getNames()).isNull();
            assertThat(pdf.getSignatureDictionaries()).isEmpty();
            assertThat(pdf.getPage(0).getAnnotations()).isEmpty();
            for (var name : pdf.getPage(0).getResources().getFontNames()) {
                assertThat(pdf.getPage(0).getResources().getFont(name).isEmbedded()).isTrue();
            }
        }
    }

    @Test
    void preservesSpanishSpecialCharactersAndEscapesRatherThanExecutingMarkup() throws Exception {
        String identifier = "Áéíóú Ññ ü — «& \\\"' <script>»";
        try (var pdf = Loader.loadPDF(generator.generate(metadata(identifier)))) {
            assertThat(new PDFTextStripper().getText(pdf)).contains(identifier);
            assertThat(pdf.getPage(0).getAnnotations()).isEmpty();
        }
    }

    @Test
    void rejectsOutputThatExceedsTheConfiguredMemoryBound() {
        var small = new CertificatePdfGenerator(renderer, 1024);
        assertThatThrownBy(() -> small.generate(metadata("SYNTHETIC-6A-CERT")))
                .isInstanceOf(PdfGenerationException.class).hasMessage("Technical PDF generation failed.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"<html><broken></html>",
            "<!DOCTYPE html [<!ENTITY x SYSTEM 'file:///not-to-be-read'>]><html>&x;</html>",
            "<html><body><img src='http://127.0.0.1:9/forbidden' /></body></html>",
            "<html><body><script>private-data</script></body></html>"})
    void rejectsMalformedOrActiveTemplatesWithoutLeakingContent(String html) {
        var damaged = mock(CertificatePreviewRenderer.class);
        when(damaged.render(any())).thenReturn(html);
        assertThatThrownBy(() -> new CertificatePdfGenerator(damaged, 1_048_576).generate(metadata("SYNTHETIC")))
                .isInstanceOf(PdfGenerationException.class).hasMessage("Technical PDF generation failed.")
                .hasNoCause();
    }

    @Test
    void sanitizesRendererFailuresAndRejectsUnsafeLimitConfiguration() {
        var broken = mock(CertificatePreviewRenderer.class);
        when(broken.render(any())).thenThrow(new IllegalStateException("private metadata"));
        assertThatThrownBy(() -> new CertificatePdfGenerator(broken, 1_048_576).generate(metadata("SYNTHETIC")))
                .isInstanceOf(PdfGenerationException.class).hasNoCause();
        assertThatThrownBy(() -> new CertificatePdfGenerator(renderer, 1_048_577))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private CertificateDocumentMetadata metadata(String identifier) {
        return new CertificateDocumentMetadata(9101, 8101, 9501, identifier,
                OffsetDateTime.parse("2026-01-02T10:00:00.123456-05:00"),
                OffsetDateTime.parse("2026-01-03T12:00:00-05:00"));
    }
}
