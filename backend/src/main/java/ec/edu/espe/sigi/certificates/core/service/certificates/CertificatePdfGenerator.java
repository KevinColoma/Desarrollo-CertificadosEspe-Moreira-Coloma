/**
 * Archivo: CertificatePdfGenerator.java. Modulo: certificados.
 * Convierte la plantilla tecnica a PDF A4 en memoria con OpenHTMLtoPDF/PDFBox.
 * XML endurecido, recursos externos denegados y salida acotada; no escribe archivos.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import com.openhtmltopdf.outputdevice.helper.ExternalResourceControlPriority;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.function.Supplier;

public final class CertificatePdfGenerator {

    public static final int DEFAULT_MAX_BYTES = 1_048_576;
    public static final int GROUPED_MAX_BYTES = 5 * 1_048_576;
    private static final String FONT = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final Set<String> ELEMENTS = Set.of("html", "head", "meta", "title", "style", "body",
            "main", "p", "h1", "table", "thead", "tbody", "tr", "th", "td", "footer", "br", "img",
            "span", "div", "strong");
    private final CertificatePreviewRenderer renderer;
    private final int maxBytes;
    private final Supplier<byte[]> signatureSupplier;
    private final FinalPdfSigner finalPdfSigner;

    @FunctionalInterface
    public interface FinalPdfSigner {
        byte[] sign(byte[] pdf, Instant signedAt, Long directorSignerId);
    }

    public CertificatePdfGenerator(CertificatePreviewRenderer renderer, int maxBytes) {
        this(renderer, maxBytes, () -> null, (pdf, signedAt, signerId) -> pdf);
    }

    public CertificatePdfGenerator(CertificatePreviewRenderer renderer, int maxBytes,
                                   Supplier<byte[]> signatureSupplier) {
        this(renderer, maxBytes, signatureSupplier, (pdf, signedAt, signerId) -> pdf);
    }

    public CertificatePdfGenerator(CertificatePreviewRenderer renderer, int maxBytes,
                                   Supplier<byte[]> signatureSupplier, FinalPdfSigner finalPdfSigner) {
        if (renderer == null || maxBytes < 1024 || maxBytes > DEFAULT_MAX_BYTES) {
            throw new IllegalArgumentException("Invalid technical PDF configuration.");
        }
        this.renderer = renderer;
        this.maxBytes = maxBytes;
        this.signatureSupplier = signatureSupplier == null ? () -> null : signatureSupplier;
        this.finalPdfSigner = finalPdfSigner == null ? (pdf, signedAt, signerId) -> pdf : finalPdfSigner;
    }

    public byte[] generate(CertificateDocumentMetadata metadata) {
        return generate(metadata, null);
    }

    public byte[] generate(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
        try {
            return generateHtml(context == null ? renderer.render(metadata) : renderer.render(metadata, context),
                    context != null, false);
        } catch (Exception failure) {
            throw new PdfGenerationException();
        }
    }

    public byte[] generateExternal(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
        try {
            var signer = context == null ? null : context.signer();
            Instant signedAt = signer == null ? metadata.issuedAt().toInstant() : signer.signedAt().toInstant();
            Long signerId = signer == null ? null : signer.directorSignerId();
            return signFinal(generateHtml(renderer.renderExternal(metadata, context), true, false),
                    false, signedAt, signerId);
        } catch (Exception failure) {
            throw new PdfGenerationException();
        }
    }

    public byte[] generateExternalPreview(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
        try {
            return generateHtml(renderer.renderExternalPreview(metadata, context), true, false);
        } catch (Exception failure) {
            throw new PdfGenerationException();
        }
    }

    // Solo HTML generado por el servidor y almacenado como snapshot H2, nunca cuerpo HTTP del cliente.
    public byte[] generateGroupedSnapshot(String html) {
        return generateGroupedSnapshot(html, null, null);
    }

    public byte[] generateGroupedSnapshot(String html, Instant signedAt, Long directorSignerId) {
        try {
            return signFinal(generateHtml(html, true, true), true, signedAt, directorSignerId);
        } catch (Exception failure) {
            throw new PdfGenerationException();
        }
    }

    public byte[] generateGroupedPreview(String html) {
        return generateHtml(html, true, true);
    }

    private byte[] generateHtml(String html, boolean demoImages, boolean grouped) {
        try {
            Document document = parse(html, demoImages);
            var output = new BoundedOutput(grouped ? GROUPED_MAX_BYTES : maxBytes);
            var builder = new PdfRendererBuilder();
            builder.withW3cDocument(document, null);
            // Excepcion cerrada para tres raster de classpath; no red, file, data, CSS, SVG o fuentes externas.
            builder.useExternalResourceAccessControl((uri, type) -> demoImages
                            && CertificatePreviewAssets.allowedRaster(uri, type),
                    ExternalResourceControlPriority.RUN_BEFORE_RESOLVING_URI);
            builder.useExternalResourceAccessControl((uri, type) -> demoImages
                            && CertificatePreviewAssets.allowedRaster(uri, type),
                    ExternalResourceControlPriority.RUN_AFTER_RESOLVING_URI);
            builder.useUriResolver((base, uri) -> demoImages && CertificatePreviewAssets.allowed(uri) ? uri : null);
            byte[] signatureImage = signatureSupplier.get();
            builder.useProtocolsStreamImplementation(
                    uri -> CertificatePreviewAssets.open(uri, signatureImage), CertificatePreviewAssets.SCHEME);
            builder.useFont(() -> CertificatePdfGenerator.class.getResourceAsStream(FONT), "TechnicalSans");
            builder.useStandard14Fonts(false);
            builder.toStream(output);
            builder.run();
            byte[] bytes = output.toByteArray();
            validate(bytes, demoImages, grouped, html);
            return bytes;
        } catch (Exception error) {
            // No propagar mensajes del parser/motor que puedan incluir metadatos privados.
            throw new PdfGenerationException();
        }
    }

    private static Document parse(String html, boolean demoImages)
            throws javax.xml.parsers.ParserConfigurationException, org.xml.sax.SAXException, java.io.IOException {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        var parser = factory.newDocumentBuilder();
        parser.setErrorHandler(new DefaultHandler() {
            @Override public void error(SAXParseException error) throws SAXParseException { throw error; }
            @Override public void fatalError(SAXParseException error) throws SAXParseException { throw error; }
        });
        var document = parser.parse(new InputSource(new StringReader(html)));
        var elements = document.getElementsByTagName("*");
        for (int i = 0; i < elements.getLength(); i++) {
            var element = (org.w3c.dom.Element) elements.item(i);
            boolean image = "img".equals(element.getTagName());
            if (!ELEMENTS.contains(element.getTagName()) || element.hasAttribute("href")
                    || (element.hasAttribute("src") && (!image || !demoImages
                    || !CertificatePreviewAssets.allowed(element.getAttribute("src"))))
                    || (image && (!demoImages || !element.hasAttribute("src") || element.hasAttribute("srcset")))) {
                throw new PdfGenerationException();
            }
        }
        return document;
    }

    private byte[] signFinal(byte[] unsigned, boolean grouped, Instant signedAt, Long directorSignerId)
            throws java.io.IOException {
        if (directorSignerId == null || signedAt == null) {
            return unsigned;
        }
        byte[] signed = finalPdfSigner.sign(unsigned, signedAt, directorSignerId);
        if (signed == null || signed == unsigned) {
            return unsigned;
        }
        validateSigned(signed, grouped);
        return signed;
    }

    private void validateSigned(byte[] bytes, boolean grouped) throws java.io.IOException {
        int limit = grouped ? GROUPED_MAX_BYTES : maxBytes;
        if (bytes.length < 512 || bytes.length > limit
                || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new PdfGenerationException();
        }
        try (var pdf = Loader.loadPDF(bytes)) {
            if (pdf.getNumberOfPages() < 1 || pdf.getNumberOfPages() > (grouped ? 100 : 1) || pdf.isEncrypted()
                    || pdf.getDocumentCatalog().getOpenAction() != null
                    || pdf.getSignatureDictionaries().size() != 1) {
                throw new PdfGenerationException();
            }
            for (var page : pdf.getPages()) {
                var size = page.getMediaBox();
                if (Math.abs(size.getWidth() - PDRectangle.A4.getWidth()) > 1
                        || Math.abs(size.getHeight() - PDRectangle.A4.getHeight()) > 1) {
                    throw new PdfGenerationException();
                }
            }
        }
    }

    private void validate(byte[] bytes, boolean demoImages, boolean grouped, String html) throws java.io.IOException {
        if (bytes.length < 512 || bytes.length > (grouped ? GROUPED_MAX_BYTES : maxBytes)
                || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new PdfGenerationException();
        }
        // Loader(byte[]) usa memoria, no el cache temporal en disco.
        try (var pdf = Loader.loadPDF(bytes)) {
            if (pdf.getNumberOfPages() < 1 || pdf.getNumberOfPages() > (grouped ? 100 : 1) || pdf.isEncrypted()
                    || pdf.getDocumentCatalog().getOpenAction() != null) {
                throw new PdfGenerationException();
            }
            for (var page : pdf.getPages()) {
                var size = page.getMediaBox();
                if (Math.abs(size.getWidth() - PDRectangle.A4.getWidth()) > 1
                        || Math.abs(size.getHeight() - PDRectangle.A4.getHeight()) > 1) {
                    throw new PdfGenerationException();
                }
            }
            if (!new PDFTextStripper().getText(pdf).contains("SIN VALIDEZ INSTITUCIONAL")
                    || !pdf.getSignatureDictionaries().isEmpty()) {
                throw new PdfGenerationException();
            }
            if (demoImages) {
                int images = 0;
                for (var page : pdf.getPages()) {
                    for (var name : page.getResources().getXObjectNames()) {
                        if (page.getResources().getXObject(name) instanceof PDImageXObject) images++;
                    }
                }
                // El motor puede omitir un recurso fallido: no entregar una vista incompleta.
                // Portada con tres activos; el fondo se repite por pagina y la firma (si existe) anade otro.
                boolean signature = html.contains("sigi-preview:signature");
                int expected = 3 + (pdf.getNumberOfPages() - 1) + (signature ? 1 : 0);
                if (images < expected) throw new PdfGenerationException();
            }
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private final int limit;
        BoundedOutput(int limit) { this.limit = limit; }
        @Override public synchronized void write(int value) {
            if (count >= limit) throw new PdfGenerationException();
            super.write(value);
        }
        @Override public synchronized void write(byte[] bytes, int offset, int length) {
            if (length > limit - count) throw new PdfGenerationException();
            super.write(bytes, offset, length);
        }
    }
}
