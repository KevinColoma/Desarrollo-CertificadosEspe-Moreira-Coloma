/**
 * Archivo: Sigi4cJdbcTimeoutsTest.java. Modulo: certificados.
 * Verifica limites revisados en ambos pools sin arrancar el driver Oracle.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.zaxxer.hikari.HikariDataSource;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sigi4cJdbcTimeoutsTest {
    @Test
    void appliesOnlyTheFourFixedDriverPropertiesBeforeAccreditationForBothPools() throws Exception {
        var ro = new Sigi4cAccreditationJdbc(false);
        var reg = new Sigi4cAccreditationJdbc(true);
        try (var pools = mockConstruction(HikariDataSource.class, (pool, context) ->
                when(pool.getConnection()).thenReturn(context.getCount() == 1 ? ro.connection : reg.connection))) {
            try (var ready = Sigi4cOperationalPreparation.prepare(Sigi4cOperationalPreparationTest.settings(),
                    new MockIdentityCatalog(Map.of("synthetic", 7101L)), new OwnResourceAccess(),
                    new ParticipationRowMapper(), mock(InternalRequestMapper.class),
                    new Sigi4cJdbcTimeouts(2500, 5000, 5, 15000))) {
                assertThat(pools.constructed()).hasSize(2);
                for (var pool : pools.constructed()) {
                    var order = inOrder(pool);
                    order.verify(pool).addDataSourceProperty("oracle.net.CONNECT_TIMEOUT", "2500");
                    order.verify(pool).addDataSourceProperty("oracle.net.OUTBOUND_CONNECT_TIMEOUT", "5000");
                    order.verify(pool).addDataSourceProperty("oracle.jdbc.loginTimeout", "5");
                    order.verify(pool).addDataSourceProperty("oracle.jdbc.ReadTimeout", "15000");
                    order.verify(pool).getConnection();
                }
            }
        }
    }
    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "unreviewed", "2147483648", ""})
    void refusesMissingInvalidOrUnboundedDriverSettings(String value) {
        var env = Sigi4cOperationalHttpHostTest.settings().withProperty("sigi4c.operational.jdbc.read-millis", value);
        assertThatThrownBy(() -> Sigi4cJdbcTimeouts.from(env)).isInstanceOf(IllegalStateException.class);
    }
}
