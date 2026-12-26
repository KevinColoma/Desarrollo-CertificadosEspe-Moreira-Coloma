/**
 * Archivo: OracleDataSourceGuard.java. Modulo: certificados.
 * Rechaza cuentas administrativas del motor en el pool y exige URL Thin sin credenciales embebidas.
 */
package ec.edu.espe.sigi.certificates.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

@Component
public class OracleDataSourceGuard implements BeanPostProcessor {

    private static final Set<String> DISALLOWED_USERS = Set.of("SYS", "SYSTEM", "SYSDBA", "SYSOPER");

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof HikariDataSource dataSource) {
            String username = dataSource.getUsername();
            if (username == null || !username.matches("[A-Za-z][A-Za-z0-9_$#]*")
                    || DISALLOWED_USERS.contains(username.toUpperCase(Locale.ROOT))
                    || dataSource.getDataSourceProperties().containsKey("user")
                    || dataSource.getDataSourceProperties().containsKey("username")) {
                throw new IllegalStateException("Oracle requires a dedicated application account.");
            }
            String url = dataSource.getJdbcUrl();
            if (url == null || !url.startsWith("jdbc:oracle:thin:@//")) {
                throw new IllegalStateException("Oracle requires a Thin service URL without embedded credentials.");
            }
        }
        return bean;
    }
}
