/**
 * Archivo: LocalMeResponseDTO.java. Modulo: certificados.
 * Contexto de sesion local: usuario, roles, permisos efectivos y cambio obligatorio de clave.
 */
package ec.edu.espe.sigi.certificates.core.dto.identity;

import java.util.List;

public record LocalMeResponseDTO(String username, String displayName, String email, List<String> roles,
                                 List<String> permissions, boolean mustChangePassword) {
}
