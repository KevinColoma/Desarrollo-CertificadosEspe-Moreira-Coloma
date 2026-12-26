/**
 * Archivo: TemplateDTO.java. Modulo: certificados.
 * Contratos de la plantilla HTML del certificado administrable.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDateTime;

public final class TemplateDTO {

    private TemplateDTO() {
    }

    public record Summary(long id, String code, String name, String version, String status,
                          LocalDateTime registeredAt, LocalDateTime updatedAt, String updatedBy,
                          long contentLength) {
    }

    public record Detail(long id, String code, String name, String version, String status,
                         LocalDateTime registeredAt, LocalDateTime updatedAt, String updatedBy,
                         String content) {
    }

    public record UpdateRequest(String version, String content) {
    }
}
