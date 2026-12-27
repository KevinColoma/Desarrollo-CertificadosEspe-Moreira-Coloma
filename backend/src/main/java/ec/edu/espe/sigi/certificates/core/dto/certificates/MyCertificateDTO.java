/**
 * Archivo: MyCertificateDTO.java. Modulo: certificados.
 * Historial de certificados emitidos al titular autenticado (individuales y agrupados).
 */
package ec.edu.espe.sigi.certificates.core.dto.certificates;

import java.time.LocalDateTime;
import java.util.List;

public final class MyCertificateDTO {
    private MyCertificateDTO() {}

    public enum Kind { INDIVIDUAL, GRUPAL }

    public record Item(Kind kind, long id, String identifier, LocalDateTime issuedAt, Long participationId,
                       Long requestId, Long itemCount) {}
    public record Page(List<Item> items, int page, int size, long totalElements, long totalPages) {}
}
