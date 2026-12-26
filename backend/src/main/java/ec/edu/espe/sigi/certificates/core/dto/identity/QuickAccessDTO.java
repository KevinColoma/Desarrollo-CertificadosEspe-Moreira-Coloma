/**
 * Archivo: QuickAccessDTO.java. Modulo: certificados.
 * Contratos del acceso rapido local: cuentas de desarrollo con su clave inicial configurada en el entorno.
 */
package ec.edu.espe.sigi.certificates.core.dto.identity;

import java.util.List;

public final class QuickAccessDTO {

    private QuickAccessDTO() {
    }

    public record Account(String username, String displayName, String role, String roleLabel, String password) {
    }

    public record Response(boolean enabled, List<Account> accounts) {
    }
}
