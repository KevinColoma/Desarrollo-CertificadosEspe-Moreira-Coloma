/**
 * Archivo: PdfDigitalSignatureServiceTest.java. Modulo: certificados.
 * Pruebas de firma CMS detached sobre PDF con identidades RSA y EC efimeras.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.model.certificates.SigningIdentity;
import ec.edu.espe.sigi.certificates.core.service.administration.ElectronicSignatureService;
import ec.edu.espe.sigi.certificates.support.TestPkcs12;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfDigitalSignatureServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");
    private static final String MASTER_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    private final PdfDigitalSignatureService service = new PdfDigitalSignatureService();
    private final ElectronicSignatureService keystore = new ElectronicSignatureService(MASTER_KEY,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private SigningIdentity identity(String algorithm) {
        byte[] p12 = "EC".equals(algorithm)
                ? TestPkcs12.selfSigned("EC", NOW.minus(1, ChronoUnit.DAYS), NOW.plus(30, ChronoUnit.DAYS))
                : TestPkcs12.valid(NOW);
        var stored = keystore.store(p12, TestPkcs12.CLAVE.toCharArray());
        return keystore.load(stored.encryptedArchive(), stored.encryptedPassword());
    }

    private static byte[] samplePdf() throws java.io.IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(72, 700);
                content.showText("SIN VALIDEZ INSTITUCIONAL");
                content.endText();
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        }
    }

    @Test
    void signsPdfWithRsaIdentityAndKeepsContentReadable() throws Exception {
        byte[] unsigned = samplePdf();
        byte[] signed = service.sign(unsigned, identity("RSA"), NOW);

        assertTrue(signed.length > unsigned.length);
        try (PDDocument document = Loader.loadPDF(signed)) {
            assertEquals(1, document.getSignatureDictionaries().size());
            PDSignature signature = document.getSignatureDictionaries().get(0);
            assertEquals(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED.getName(), signature.getSubFilter());
            assertEquals(TestPkcs12.HOLDER, signature.getName());
            assertNotNull(signature.getSignDate());
            assertTrue(signature.getContents(signed).length > 0);
            assertTrue(new PDFTextStripper().getText(document).contains("SIN VALIDEZ INSTITUCIONAL"));
        }
    }

    @Test
    void signsPdfWithEcIdentity() throws Exception {
        byte[] signed = service.sign(samplePdf(), identity("EC"), NOW);
        assertTrue(signed.length > 0);
    }

    @Test
    void rejectsInvalidInputsAndAlreadySignedPdfs() throws Exception {
        SigningIdentity rsa = identity("RSA");
        byte[] unsigned = samplePdf();
        assertThrows(PdfGenerationException.class, () -> service.sign(null, rsa, NOW));
        assertThrows(PdfGenerationException.class, () -> service.sign(new byte[0], rsa, NOW));
        assertThrows(PdfGenerationException.class, () -> service.sign(unsigned, null, NOW));
        assertThrows(PdfGenerationException.class, () -> service.sign(unsigned, rsa, null));
        assertThrows(PdfGenerationException.class, () -> service.sign(new byte[]{1, 2, 3}, rsa, NOW));

        byte[] signed = service.sign(unsigned, rsa, NOW);
        assertThrows(PdfGenerationException.class, () -> service.sign(signed, rsa, NOW));
    }
}
