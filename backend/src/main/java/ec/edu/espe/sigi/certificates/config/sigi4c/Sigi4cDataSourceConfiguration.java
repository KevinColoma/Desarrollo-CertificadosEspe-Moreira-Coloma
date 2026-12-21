
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        name = "sigi4c.enabled",
        havingValue = "true")
public class Sigi4cDataSourceConfiguration {

    @Bean(destroyMethod = "close")
    public Pools sigi4cPools(Environment env) {
        return sigi4cPools(env, null);
    }

    // Solo el orquestador explicito utiliza los limites revisados; no cambia el host habitual.
    Pools sigi4cPools(Environment env, Sigi4cJdbcTimeouts timeouts) {
        // La aprobacion es independiente de la URL y precede incluso a la creacion de Hikari.
        String url = Sigi4cDestinationPolicy.authorize(
                required(env, "sigi4c.jdbc-url"),
                required(env, "sigi4c.authorized-destination.host"),
                required(env, "sigi4c.authorized-destination.port"),
                required(env, "sigi4c.authorized-destination.service"));

        String roPassword = required(env, "sigi4c.ro.password");
        String regPassword = required(env, "sigi4c.reg.password");

        HikariDataSource ro = createPool(
                url, "SIGI4C_RO", roPassword, "sigi4c-ro", timeouts);

        try {
            HikariDataSource reg = createPool(
                    url, "SIGI4C_REG", regPassword, "sigi4c-reg", timeouts);
            return new Pools(ro, reg);
        } catch (RuntimeException failure) {
            ro.close();
            throw failure;
        }
    }

    private static String required(Environment env, String key) {
        String value = env.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Falta configuracion obligatoria: " + key);
        }
        return value;
    }

    private static HikariDataSource createPool(
            String url,
            String username,
            String password,
            String poolName, Sigi4cJdbcTimeouts timeouts) {

        // Constructor vacio: el pool inicia bajo demanda.
        HikariDataSource pool = new HikariDataSource();
        pool.setPoolName(poolName);
        pool.setJdbcUrl(url);
        pool.setUsername(username);
        pool.setPassword(password);
        pool.setMaximumPoolSize(2);
        pool.setMinimumIdle(0);
        pool.setConnectionTimeout(5000);
        if (timeouts != null) timeouts.apply(pool);
        return pool;
    }

    /**
     * No implementa DataSource para no alterar
     * la autoconfiguracion de JPA existente.
     */
    public static final class Pools implements AutoCloseable {

        private final HikariDataSource roPool;
        private final HikariDataSource regPool;
        private final DataSource read;
        private final DataSource register;

        private Pools(
                HikariDataSource roPool,
                HikariDataSource regPool) {

            this.roPool = roPool;
            this.regPool = regPool;

            this.read = new VerifiedSigi4cDataSource(
                    roPool, Sigi4cConnectionGuard.Purpose.READ);

            this.register = new VerifiedSigi4cDataSource(
                    regPool, Sigi4cConnectionGuard.Purpose.REGISTER);
        }

        public DataSource read() {
            return read;
        }

        public DataSource register() {
            return register;
        }

        @Override
        public void close() {
            try {
                regPool.close();
            } finally {
                roPool.close();
            }
        }
    }
}
