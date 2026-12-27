/**
 * Archivo: SignerDTO.java. Modulo: certificados.
 * Contratos de administracion del director firmante, de la firma visual activa y de su firma electronica.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class SignerDTO {

    private SignerDTO() {
    }

    public record ElectronicSignature(String alias, String holder, String issuer, String serial,
                                      String fingerprint, LocalDate validFrom, LocalDate validTo,
                                      LocalDateTime registeredAt) {
    }

    public record Summary(long id, long personId, String personName, String position, LocalDate startDate,
                          LocalDate endDate, String status, String contentType, long imageBytes,
                          LocalDateTime registeredAt, ElectronicSignature electronicSignature) {
    }

    public record NewPerson(String identification, String teacherId, String firstNames, String lastNames,
                            String email, String department) {
    }

    public record P12Upload(String base64, String password) {
    }

    public record CreateRequest(Long personId, NewPerson newPerson, String position, LocalDate startDate,
                                String contentType, String imageBase64, P12Upload electronicSignature) {
    }

    public record UpdateRequest(Long personId, NewPerson newPerson, String position, LocalDate startDate,
                                String contentType, String imageBase64, P12Upload electronicSignature,
                                Boolean removeElectronicSignature) {
    }

    @SuppressWarnings("java:S6218") // DTO de imagen: no se compara por contenido.
    public record Active(long id, long personId, String name, String position, LocalDate startDate,
                         String contentType, byte[] image) {
    }

    public record PersonOption(long personId, String identification, String fullName) {
    }
}
