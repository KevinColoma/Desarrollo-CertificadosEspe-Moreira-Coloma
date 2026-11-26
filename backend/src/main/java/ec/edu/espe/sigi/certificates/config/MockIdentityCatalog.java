/**
 * Archivo: MockIdentityCatalog.java. Modulo: certificados.
 * Configura la lista cerrada de alias ficticios admitidos por el host local.
 */
package ec.edu.espe.sigi.certificates.config;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Map;

@Validated
@ConfigurationProperties("app.auth.mock")
public record MockIdentityCatalog(Map<@Pattern(regexp = ALIAS_PATTERN) String, @Positive Long> aliases) {

    public static final String ALIAS_PATTERN = "[a-z][a-z0-9-]{0,63}";

    public MockIdentityCatalog {
        aliases = aliases == null ? Map.of() : Map.copyOf(aliases);
    }
}
