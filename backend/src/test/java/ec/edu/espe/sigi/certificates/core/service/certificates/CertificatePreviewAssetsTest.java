/**
 * Archivo: CertificatePreviewAssetsTest.java. Modulo: certificados.
 * Lista cerrada de raster de classpath; rechaza URL/rutas ajenas tambien en el parser.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.EnumSource;
import com.openhtmltopdf.outputdevice.helper.ExternalResourceType;
import javax.imageio.ImageIO;
import java.time.OffsetDateTime;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CertificatePreviewAssetsTest {
    @Test void packagesOriginalLogosExactlyAndCropsTheBackgroundProportionallyInMemory() throws Exception {
        for (String name : List.of("Espe-logo100.png", "logo.png")) {
            String uri = name.startsWith("Espe") ? CertificatePreviewAssets.LOGO : CertificatePreviewAssets.CREST;
            try (var packaged = getClass().getResourceAsStream("/certificates/preview/assets/" + name);
                 var stream = CertificatePreviewAssets.open(uri).getStream()) {
                assertThat(stream.readAllBytes()).isEqualTo(packaged.readAllBytes());
            }
        }
        try (var stream = CertificatePreviewAssets.open(CertificatePreviewAssets.BACKGROUND).getStream()) {
            var bytes = stream.readAllBytes();
            assertThat(bytes.length).isLessThan(800_000);
            var image = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            assertThat((double) image.getWidth() / image.getHeight()).isCloseTo(210d / 297d, within(0.001));
            assertThat(image.getWidth()).isEqualTo(1536); // sin reducir la resolucion horizontal original
        }
    }

    @ParameterizedTest @ValueSource(strings = {"http://127.0.0.1:9/private", "https://example.invalid/image.png",
            "file:///etc/passwd", "data:image/png;base64,AAAA", "classpath:/application.yml",
            "sigi-preview:../logo.png", "sigi-preview:crest?path=secret", "sigi-preview:crest/../../secret"})
    void refusesAnythingOutsideTheExactThreeNames(String uri) {
        assertThat(CertificatePreviewAssets.allowed(uri)).isFalse();
        assertThatThrownBy(() -> CertificatePreviewAssets.open(uri)).isInstanceOf(PdfGenerationException.class);
        var renderer = mock(CertificatePreviewRenderer.class);
        when(renderer.render(any(), any())).thenReturn("<html><body><img src=\"" + uri + "\" /></body></html>");
        assertThatThrownBy(() -> new CertificatePdfGenerator(renderer, 1_048_576).generate(metadata(), context()))
                .isInstanceOf(PdfGenerationException.class).hasNoCause();
    }

    @Test void retainsTheLegacyBanOnImagesWithoutTheDemoContext() {
        var renderer = mock(CertificatePreviewRenderer.class);
        when(renderer.render(any())).thenReturn("<html><body><img src=\"sigi-preview:crest\" /></body></html>");
        assertThatThrownBy(() -> new CertificatePdfGenerator(renderer, 1_048_576).generate(metadata()))
                .isInstanceOf(PdfGenerationException.class);
    }

    @ParameterizedTest @EnumSource(ExternalResourceType.class)
    void evenTheAllowedNamesCannotLoadCssFontsSvgOrOtherResourceTypes(ExternalResourceType type) {
        assertThat(CertificatePreviewAssets.allowedRaster(CertificatePreviewAssets.CREST, type))
                .isEqualTo(type == ExternalResourceType.IMAGE_RASTER);
    }

    @Test void neverReturnsASuccessfulDemoPdfWithMissingBrandImages() {
        var renderer = mock(CertificatePreviewRenderer.class);
        when(renderer.render(any(), any())).thenReturn(
                "<html><body><p>SIN VALIDEZ INSTITUCIONAL</p></body></html>");
        assertThatThrownBy(() -> new CertificatePdfGenerator(renderer, 1_048_576).generate(metadata(), context()))
                .isInstanceOf(PdfGenerationException.class).hasNoCause();
    }

    private static CertificateDocumentMetadata metadata() {
        var time = OffsetDateTime.parse("2026-12-05T07:00:00-05:00");
        return new CertificateDocumentMetadata(10000, 8104, 10000, "SYNTHETIC", time, time);
    }
    private static CertificatePreviewContext context() {
        return new CertificatePreviewContext("Carlos Alberto Andrade Vega", new ParticipationDetailResponseDTO(8104, "LIBRO",
                "Libro", "REGISTRADA", null, null, null, List.of(), null, null, List.of()));
    }
}
