/**
 * Archivo: CertificatePdfGeneratorTest.java. Modulo: certificados.
 * Pruebas de firma final por firmante del documento, fecha alineada y vistas previas sin firma.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.DirectProject;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateSigner;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import ec.edu.espe.sigi.certificates.core.model.certificates.SigningIdentity;
import ec.edu.espe.sigi.certificates.core.service.administration.ElectronicSignatureService;
import ec.edu.espe.sigi.certificates.support.TestPkcs12;
import org.apache.pdfbox.Loader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CertificatePdfGeneratorTest {

    private static final Instant SIGNING_NOW = OffsetDateTime.of(2026, 1, 3, 9, 30, 0, 0, ZoneOffset.ofHours(-5)).toInstant();
    private static final ZoneOffset ZONE = ZoneOffset.ofHours(-5);
    

    private final PdfDigitalSignatureService digitalSigner = new PdfDigitalSignatureService();
    private ParticipationDetailResponseDTO participation;
    private CertificateDocumentMetadata metadata;
    private SigningIdentity identity;

    @BeforeEach
    void setUp() {
        participation = new ParticipationDetailResponseDTO(8101L, "PROYECTO", "Proyecto de prueba",
                "REGISTRADA", LocalDateTime.of(2026, 1, 1, 0, 0), LocalDateTime.of(2026, 12, 31, 0, 0),
                null, List.of(new ParticipationDetailResponseDTO.Function("Coordinador", "Gestión")),
                new DirectProject(8801L, "PROY-1", "Proyecto de prueba", "EN_EJECUCION",
                        LocalDateTime.of(2026, 1, 1, 0, 0), null, null, null),
                null, List.of());
        metadata = new CertificateDocumentMetadata(9101L, 8101L, 9501L, "CERT-2026-9501",
                OffsetDateTime.of(2026, 1, 2, 10, 0, 0, 0, ZoneOffset.ofHours(-5)),
                OffsetDateTime.of(2026, 1, 3, 12, 0, 0, 0, ZoneOffset.ofHours(-5)));
        var keystore = new ElectronicSignatureService(
                Base64.getEncoder().encodeToString(new byte[32]), Clock.fixed(SIGNING_NOW, ZoneOffset.UTC));
        var stored = keystore.store(TestPkcs12.valid(SIGNING_NOW), TestPkcs12.CLAVE.toCharArray());
        identity = keystore.load(stored.encryptedArchive(), stored.encryptedPassword());
    }

    private CertificatePreviewContext context(Long directorSignerId) {
        return new CertificatePreviewContext("Titular Uno", participation, "Computación",
                new CertificateSigner("Directora Prueba", "Directora de Investigación",
                        OffsetDateTime.of(2026, 1, 3, 9, 30, 0, 0, ZONE), directorSignerId));
    }

    private CertificatePdfGenerator generator(CertificatePdfGenerator.FinalPdfSigner signer) {
        var renderer = new CertificatePreviewRenderer();
        return new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES, () -> null, signer);
    }

    @Test
    void externalFinalPdfIsSignedWithDocumentSignerAndSigningDate() throws Exception {
        AtomicReference<Instant> signedAt = new AtomicReference<>();
        AtomicReference<Long> signerId = new AtomicReference<>();
        var calls = new AtomicInteger();
        var generator = generator((pdf, at, id) -> {
            calls.incrementAndGet();
            signedAt.set(at);
            signerId.set(id);
            return digitalSigner.sign(pdf, identity, at);
        });
        byte[] pdf = generator.generateExternal(metadata, context(55L));
        assertEquals(1, calls.get());
        assertEquals(OffsetDateTime.of(2026, 1, 3, 9, 30, 0, 0, ZONE).toInstant(), signedAt.get());
        assertEquals(55L, signerId.get());
        try (var document = Loader.loadPDF(pdf)) {
            assertEquals(1, document.getSignatureDictionaries().size());
            assertNotNull(document.getSignatureDictionaries().get(0).getContents(pdf));
        }
    }

    @Test
    void previewsAreNeverSigned() throws Exception {
        var calls = new AtomicInteger();
        var generator = generator((pdf, at, id) -> {
            calls.incrementAndGet();
            return digitalSigner.sign(pdf, identity, at);
        });
        byte[] preview = generator.generateExternalPreview(metadata, context(55L));
        assertEquals(0, calls.get());
        try (var document = Loader.loadPDF(preview)) {
            assertTrue(document.getSignatureDictionaries().isEmpty());
        }
        byte[] groupedPreview = generator.generateGroupedPreview(
                new CertificatePreviewRenderer().renderGroupedPreview(groupedDocument()));
        assertEquals(0, calls.get());
        try (var document = Loader.loadPDF(groupedPreview)) {
            assertTrue(document.getSignatureDictionaries().isEmpty());
        }
    }

    @Test
    void documentsWithoutSignerIdentityStayUnsigned() throws Exception {
        var calls = new AtomicInteger();
        var generator = generator((pdf, at, id) -> {
            calls.incrementAndGet();
            return digitalSigner.sign(pdf, identity, at);
        });
        byte[] noSignerId = generator.generateExternal(metadata, context(null));
        assertEquals(0, calls.get());
        try (var document = Loader.loadPDF(noSignerId)) {
            assertTrue(document.getSignatureDictionaries().isEmpty());
        }
        byte[] withoutSigner = new CertificatePdfGenerator(new CertificatePreviewRenderer(),
                CertificatePdfGenerator.DEFAULT_MAX_BYTES, () -> null).generateExternal(metadata,
                new CertificatePreviewContext("Titular Uno", participation));
        assertTrue(withoutSigner.length > 0);
    }

    @Test
    void groupedSnapshotSignsWithStoredSignerAndDate() throws Exception {
        var renderer = new CertificatePreviewRenderer();
        String html = renderer.renderGrouped(groupedDocument());
        Instant issuedAt = OffsetDateTime.of(2026, 1, 3, 9, 30, 0, 0, ZONE).toInstant();
        var generator = generator((pdf, at, id) -> digitalSigner.sign(pdf, identity, at));
        byte[] pdf = generator.generateGroupedSnapshot(html, issuedAt, 55L);
        try (var document = Loader.loadPDF(pdf)) {
            assertEquals(1, document.getSignatureDictionaries().size());
        }
        byte[] legacy = generator.generateGroupedSnapshot(html);
        try (var document = Loader.loadPDF(legacy)) {
            assertTrue(document.getSignatureDictionaries().isEmpty());
        }
    }

    @Test
    void rejectsSignerResultThatIsNotAValidSignedPdf() {
        var renderer = new CertificatePreviewRenderer();
        var generator = new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES, () -> null,
                (pdf, at, id) -> new byte[]{1, 2, 3});
        assertThrows(PdfGenerationException.class, () -> generator.generateExternal(metadata, context(55L)));
        var copy = new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES, () -> null,
                (pdf, at, id) -> java.util.Arrays.copyOf(pdf, pdf.length));
        assertThrows(PdfGenerationException.class, () -> copy.generateExternal(metadata, context(55L)));
    }

    private GroupedCertificateDocument groupedDocument() {
        return new GroupedCertificateDocument("CERT-GRUPAL-7", "Titular Uno",
                OffsetDateTime.of(2026, 1, 3, 9, 30, 0, 0, ZONE), List.of(participation), "Computación",
                new CertificateSigner("Directora Prueba", "Directora de Investigación",
                        OffsetDateTime.of(2026, 1, 3, 9, 30, 0, 0, ZONE), 55L));
    }

    @Test
    void rejectsInvalidConfiguration() {
        var renderer = new CertificatePreviewRenderer();
        assertThrows(IllegalArgumentException.class, () -> new CertificatePdfGenerator(renderer, 100));
        assertThrows(IllegalArgumentException.class,
                () -> new CertificatePdfGenerator(renderer, CertificatePdfGenerator.DEFAULT_MAX_BYTES + 1));
        assertThrows(PdfGenerationException.class,
                () -> new CertificatePdfGenerator(renderer, 1024).generate(null));
    }
}
