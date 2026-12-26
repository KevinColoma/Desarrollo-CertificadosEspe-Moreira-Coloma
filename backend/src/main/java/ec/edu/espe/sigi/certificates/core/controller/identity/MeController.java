/**
 * Archivo: MeController.java. Modulo: certificados.
 * Devuelve el usuario, roles y permisos efectivos del contexto de seguridad vigente.
 */
package ec.edu.espe.sigi.certificates.core.controller.identity;

import ec.edu.espe.sigi.certificates.core.dto.identity.LocalMeResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.identity.MeResponseDTO;
import ec.edu.espe.sigi.certificates.security.LocalPrincipal;
import ec.edu.espe.sigi.certificates.security.SecurityUtils;
import ec.edu.espe.sigi.certificates.utils.ApiConstants;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiConstants.API_V1 + ApiConstants.PRIVATE + "/me")
public class MeController {

    @GetMapping
    public ResponseEntity<?> me(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof LocalPrincipal local) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(new LocalMeResponseDTO(local.username(), local.displayName(), local.email(),
                            local.roles(), local.permissions(), local.mustChangePassword()));
        }

        return ResponseEntity.ok(new MeResponseDTO(
                SecurityUtils.getUsername(),
                SecurityUtils.getDisplayName(),
                SecurityUtils.getEmail(),
                attribute("USER_ID", "user_id", "userId", "employee_number"),
                attribute("CEDULA", "cedula", "IDENTIFICACION", "identificacion"),
                attribute("CORREO_PERSONAL", "correoPersonal", "personal_email"),
                attribute("TIPO", "tipo", "person_type"),
                attribute("UBICACION", "ubicacion", "location"),
                attribute("GRADO", "grado", "degree"),
                attribute("ESCALAFON", "escalafon", "scale"),
                attribute("NACIONALIDAD", "nacionalidad", "nationality"),
                attribute("SEXO", "sexo", "gender"),
                attribute("URLFOTO", "urlfoto", "photoUrl", "picture"),
                SecurityUtils.getRoles()
        ));
    }

    private String attribute(String... keys) {
        var principal = SecurityUtils.getPrincipal();
        if (principal == null) {
            return null;
        }
        for (String key : keys) {
            Object value = SecurityUtils.getPresentationAttribute(key);
            if (value != null && !value.toString().isBlank()) {
                return value.toString().trim();
            }
        }
        return null;
    }
}
