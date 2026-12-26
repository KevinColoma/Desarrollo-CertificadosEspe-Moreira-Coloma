/**
 * Archivo: CsrfResponseDTO.java. Modulo: certificados.
 * Token CSRF de la sesion local para el encabezado configurado.
 */
package ec.edu.espe.sigi.certificates.core.dto.identity;

public record CsrfResponseDTO(String headerName, String token) {
}
