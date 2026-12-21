/**
 * Archivo: Sigi4cJdbcTimeouts.java. Modulo: certificados.
 * Limites explicitos para el driver Oracle; no acepta propiedades JDBC arbitrarias.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.core.env.Environment;

public record Sigi4cJdbcTimeouts(int connectMillis, int outboundMillis, int loginSeconds, int readMillis) {
    public Sigi4cJdbcTimeouts {
        if (connectMillis <= 0 || outboundMillis <= 0 || loginSeconds <= 0 || readMillis <= 0) {
            throw new IllegalArgumentException("Positive reviewed JDBC timeouts are required.");
        }
    }

    static Sigi4cJdbcTimeouts from(Environment env) {
        try {
            return new Sigi4cJdbcTimeouts(
                    Integer.parseInt(env.getRequiredProperty("sigi4c.operational.jdbc.connect-millis")),
                    Integer.parseInt(env.getRequiredProperty("sigi4c.operational.jdbc.outbound-millis")),
                    Integer.parseInt(env.getRequiredProperty("sigi4c.operational.jdbc.login-seconds")),
                    Integer.parseInt(env.getRequiredProperty("sigi4c.operational.jdbc.read-millis")));
        } catch (IllegalArgumentException failure) {
            throw new IllegalStateException("Incomplete or invalid operational JDBC timeouts.");
        }
    }

    void apply(HikariDataSource pool) {
        // Nombres corroborados contra OracleConnection del ojdbc11 21.9 instalado.
        // Propiedades, NO setLoginTimeout sobre un pool que podria iniciarse al llamar al setter.
        pool.addDataSourceProperty("oracle.net.CONNECT_TIMEOUT", Integer.toString(connectMillis));
        pool.addDataSourceProperty("oracle.net.OUTBOUND_CONNECT_TIMEOUT", Integer.toString(outboundMillis));
        pool.addDataSourceProperty("oracle.jdbc.loginTimeout", Integer.toString(loginSeconds));
        pool.addDataSourceProperty("oracle.jdbc.ReadTimeout", Integer.toString(readMillis));
    }
}
