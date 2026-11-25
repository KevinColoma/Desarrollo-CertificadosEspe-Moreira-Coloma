/**
 * Archivo: MeResponseDTO.java.
 * Modulo: certificados.
 * Que hace: representa al usuario autenticado y sus roles.
 * Descripcion: simula el contrato que SIGI proveera mas adelante.
 */
package ec.edu.espe.sigi.certificates.core.dto.identity;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;


@Getter
@AllArgsConstructor
public class MeResponseDTO {

    private final String username;
    private final String displayName;
    private final String email;
    private final String institutionalId;
    private final String identification;
    private final String personalEmail;
    private final String personType;
    private final String location;
    private final String degree;
    private final String escalafon;
    private final String nationality;
    private final String gender;
    private final String photoUrl;
    private final List<String> roles;
}
