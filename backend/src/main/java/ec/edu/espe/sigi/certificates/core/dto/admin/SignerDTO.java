/**
 * Archivo: SignerDTO.java. Modulo: certificados.
 * Contratos de administracion del director firmante y de la firma visual activa.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class SignerDTO {

    private SignerDTO() {
    }

    public record Summary(long id, long personId, String personName, String position, LocalDate startDate,
                          LocalDate endDate, String status, String contentType, long imageBytes,
                          LocalDateTime registeredAt) {
    }

    public record CreateRequest(Long personId, String position, LocalDate startDate, String contentType,
                                String imageBase64) {
    }

    @SuppressWarnings("java:S6218") // DTO de imagen: no se compara por contenido.
    public record Active(long id, long personId, String name, String position, LocalDate startDate,
                         String contentType, byte[] image) {
    }

    public record PersonOption(long personId, String identification, String fullName) {
    }
}
