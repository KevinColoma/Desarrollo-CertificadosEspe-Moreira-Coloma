/**
 * Archivo: PdfGenerationException.java. Modulo: certificados.
 * Fallo neutral de generacion PDF, sin exponer contenido o detalles del motor.
 */
package ec.edu.espe.sigi.certificates.core.exception;

public final class PdfGenerationException extends RuntimeException {
    public PdfGenerationException() {
        super("Technical PDF generation failed.");
    }
}
