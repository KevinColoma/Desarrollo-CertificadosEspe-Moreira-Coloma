/**
 * Archivo: CertificatePreviewRendererTest.java. Modulo: certificados.
 * Prueba la preparacion y plantilla tecnicas con datos sinteticos, sin Spring ni Oracle.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO.CertificateSummary;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapper;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapperImpl;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.*;

class CertificatePreviewRendererTest {

    private final CertificateDocumentMapper mapper = new CertificateDocumentMapperImpl();
    private final CertificatePreviewRenderer renderer = new CertificatePreviewRenderer();
    private final OffsetDateTime requestedAt = OffsetDateTime.parse("2026-01-02T10:00:00.123456-05:00");
    private final OffsetDateTime issuedAt = OffsetDateTime.parse("2026-01-03T12:00:00-05:00");

    @Test
    void preparesOnlyExistingMetadataWithoutChangingIdentifiersOrDates() {
        var metadata = mapper.toMetadata(issued("SYNTHETIC-6A-CERT"));
        assertThat(metadata).isEqualTo(new CertificateDocumentMetadata(
                9101, 8101, 9501, "SYNTHETIC-6A-CERT", requestedAt, issuedAt));
        assertThat(renderer.render(metadata)).contains(
                "SYNTHETIC-6A-CERT", "2026-01-02T10:00:00.123456-05:00", "2026-01-03T12:00:00-05:00",
                ">9101<", ">8101<", ">9501<");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"REGISTRADA", "EN_REVISION", "OBSERVADA", "APROBADA", "DENEGADA",
            "CERRADA_SIN_EMISION", "emitida"})
    void rejectsNonIssuedStatesEvenIfTheyContainCertificateMetadata(String status) {
        var request = new InternalRequestResponseDTO(9101, 8101, status, requestedAt,
                new CertificateSummary(9501, "SYNTHETIC-6A-CERT", issuedAt));
        assertThatThrownBy(() -> mapper.toMetadata(request)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNullInputOrIssuedStatusWithoutACertificateRatherThanInventingIt() {
        assertThatThrownBy(() -> mapper.toMetadata(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> mapper.toMetadata(new InternalRequestResponseDTO(
                9102, 8102, "EMITIDA", requestedAt, null))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> renderer.render(null)).isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, 10_000_000_000L})
    void rejectsIdsOutsideTheExistingOracleModel(long invalidId) {
        assertThatThrownBy(() -> new CertificateDocumentMetadata(invalidId, 8101, 9501,
                "SYNTHETIC-6A-CERT", requestedAt, issuedAt)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CertificateDocumentMetadata(9101, invalidId, 9501,
                "SYNTHETIC-6A-CERT", requestedAt, issuedAt)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CertificateDocumentMetadata(9101, 8101, invalidId,
                "SYNTHETIC-6A-CERT", requestedAt, issuedAt)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void rejectsIncompleteCertificateIdentifiers(String identifier) {
        assertThatThrownBy(() -> mapper.toMetadata(issued(identifier))).isInstanceOf(RuntimeException.class);
    }

    @Test
    void rejectsMissingDatesAndIdentifiersExceedingTheExistingColumn() {
        assertThatThrownBy(() -> mapper.toMetadata(issued("x".repeat(101))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> mapper.toMetadata(new InternalRequestResponseDTO(9101, 8101,
                "EMITIDA", null, new CertificateSummary(9501, "SYNTHETIC", issuedAt))))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> mapper.toMetadata(new InternalRequestResponseDTO(9101, 8101,
                "EMITIDA", requestedAt, new CertificateSummary(9501, "SYNTHETIC", null))))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void escapesAllDynamicTextWithoutReinterpretingTokensOrEntities() {
        var html = renderer.render(mapper.toMetadata(issued("<script>\"&'{{requestId}}$\\</script>")));
        assertThat(html).contains("&lt;script&gt;&quot;&amp;&#39;{{requestId}}$\\&lt;/script&gt;")
                .doesNotContain("<script>", "&amp;lt;");
    }

    @Test
    void keepsTemplateDeterministicWatermarkedAndFreeOfActiveOrExternalContent() {
        var metadata = mapper.toMetadata(issued("SYNTHETIC-6A-CERT"));
        var html = renderer.render(metadata);
        assertThat(renderer.render(metadata)).isEqualTo(html);
        assertThat(html).contains("data-template-version=\"metadata-v1\"", "SIN VALIDEZ INSTITUCIONAL",
                "Sin firma", "default-src 'none'", "base-uri 'none'", "form-action 'none'", "@page { size: A4;");
        assertThat(html).doesNotContain("<script", "<img", "<iframe", "<form", "src=", "href=", "url(",
                "{{requestId}}", "{{identifier}}", "LAB4C-CERTIFICADO");
    }

    private InternalRequestResponseDTO issued(String identifier) {
        return new InternalRequestResponseDTO(9101, 8101, "EMITIDA", requestedAt,
                new CertificateSummary(9501, identifier, issuedAt));
    }
}
