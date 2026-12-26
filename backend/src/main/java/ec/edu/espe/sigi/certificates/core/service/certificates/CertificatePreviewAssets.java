/**
 * Archivo: CertificatePreviewAssets.java. Modulo: certificados.
 * Tres imagenes locales permitidas para la propuesta academica; sin rutas/URLs del cliente.
 * Fondo proporcional A4 y JPEG en memoria para conservar el limite PDF de 1 MiB.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import com.openhtmltopdf.extend.FSStream;
import com.openhtmltopdf.outputdevice.helper.ExternalResourceType;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.IIOImage;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.Reader;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class CertificatePreviewAssets {
    static final String SCHEME = "sigi-preview";
    static final String LOGO = SCHEME + ":institution-logo";
    static final String CREST = SCHEME + ":crest";
    static final String BACKGROUND = SCHEME + ":background";
    static final String SIGNATURE = SCHEME + ":signature";
    private static final String ROOT = "/certificates/preview/assets/";
    private static final Map<String, String> FILES = Map.of(
            LOGO, "Espe-logo100.png", CREST, "logo.png", BACKGROUND, "fondos-certficados-espe.jpeg",
            SIGNATURE, "firma-director-demo.png");
    private static final int MAX_SOURCE_BYTES = 5 * 1024 * 1024;
    private static final long MAX_PIXELS = 6_000_000;
    private static final Map<String, byte[]> CACHE = new ConcurrentHashMap<>();

    private CertificatePreviewAssets() {}

    static boolean allowed(String uri) { return uri != null && FILES.containsKey(uri); }
    static boolean allowedRaster(String uri, ExternalResourceType type) {
        return type == ExternalResourceType.IMAGE_RASTER && allowed(uri);
    }

    static FSStream open(String uri) {
        return open(uri, null);
    }

    static FSStream open(String uri, byte[] signatureOverride) {
        if (!allowed(uri)) throw new PdfGenerationException();
        byte[] bytes = SIGNATURE.equals(uri) && signatureOverride != null && signatureOverride.length > 0
                ? signatureOverride
                : CACHE.computeIfAbsent(uri, CertificatePreviewAssets::load);
        return new FSStream() {
            @Override public InputStream getStream() { return new ByteArrayInputStream(bytes); }
            @Override public Reader getReader() { throw new PdfGenerationException(); }
        };
    }

    private static byte[] load(String uri) {
        try (var source = CertificatePreviewAssets.class.getResourceAsStream(ROOT + FILES.get(uri))) {
            if (source == null) throw new PdfGenerationException();
            byte[] bytes = source.readNBytes(MAX_SOURCE_BYTES + 1);
            if (bytes.length > MAX_SOURCE_BYTES) throw new PdfGenerationException();
            BufferedImage image;
            // No caches de disco ni decodificacion sin comprobar dimensiones/formato primero.
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw new PdfGenerationException();
                var reader = readers.next();
                try {
                    reader.setInput(input, true, true);
                    String expected = BACKGROUND.equals(uri) ? "JPEG" : "PNG";
                    if (!expected.equalsIgnoreCase(reader.getFormatName())) throw new PdfGenerationException();
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width < 1 || height < 1 || (long) width * height > MAX_PIXELS) throw new PdfGenerationException();
                    image = reader.read(0);
                } finally { reader.dispose(); }
            }
            if (!BACKGROUND.equals(uri)) return bytes; // Logotipos sin reducir resolucion o alterar sus bytes.
            // "Cover" centrado: conservar escala y recortar solo el excedente decorativo.
            int width = Math.min(image.getWidth(), (int) Math.round(image.getHeight() * 210d / 297d));
            int height = Math.min(image.getHeight(), (int) Math.round(image.getWidth() * 297d / 210d));
            var cropped = image.getSubimage((image.getWidth() - width) / 2, (image.getHeight() - height) / 2, width, height);
            var encoded = new ByteArrayOutputStream();
            var writer = ImageIO.getImageWritersByFormatName("JPEG").next();
            try (var output = new MemoryCacheImageOutputStream(encoded)) {
                writer.setOutput(output);
                var parameters = writer.getDefaultWriteParam();
                parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                parameters.setCompressionQuality(0.80f);
                writer.write(null, new IIOImage(cropped, null, null), parameters);
            } finally { writer.dispose(); }
            return encoded.toByteArray();
        } catch (Exception failure) {
            throw new PdfGenerationException();
        }
    }
}
