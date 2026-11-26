/**
 * Archivo: MockPrincipal.java. Modulo: certificados.
 * Identidad de una peticion local, resuelta por el servidor.
 */
package ec.edu.espe.sigi.certificates.security;

import java.security.Principal;
import java.util.List;

public record MockPrincipal(String alias, long personId, String displayName, List<String> roles) implements Principal {

    public MockPrincipal {
        roles = List.copyOf(roles);
    }

    @Override
    public String getName() {
        return alias;
    }
}
