/**
 * Archivo: OracleDataSourceGuard.java. Modulo: certificados.
 * Rechaza cuentas propietarias o administrativas en el pool de Oracle.
 */
package ec.edu.espe.sigi.certificates.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

@Component
public class OracleDataSourceGuard implements BeanPostProcessor {

    private static final Set<String> DISALLOWED_USERS = Set.of("TESIS_ESPE", "CERTIFICADOS", "SYS", "SYSTEM");

    private final Environment environment;

    public OracleDataSourceGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof HikariDataSource dataSource) {
            String username = dataSource.getUsername();
            var driverProperties = dataSource.getDataSourceProperties();
            if (username == null || !username.matches("[A-Za-z][A-Za-z0-9_$#]*")
                    || DISALLOWED_USERS.contains(username.toUpperCase(Locale.ROOT))
                    || driverProperties.containsKey("user") || driverProperties.containsKey("username")) {
                throw new IllegalStateException("Oracle requires a dedicated non-owner account.");
            }
            if (environment.matchesProfiles("mock") && !"TESIS_APP_RO".equalsIgnoreCase(username)) {
                throw new IllegalStateException("Mock identity requires the TESIS_APP_RO account.");
            }

            String url = dataSource.getJdbcUrl();
            if (url == null || !url.startsWith("jdbc:oracle:thin:@//")) {
                throw new IllegalStateException("Oracle requires a Thin service URL without embedded credentials.");
            }
        }
        return bean;
    }
}
