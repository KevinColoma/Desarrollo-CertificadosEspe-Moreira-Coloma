
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.aop.framework.ProxyFactory;
import org.aopalliance.intercept.MethodInterceptor;

import javax.sql.DataSource;
import java.util.Objects;

/**
 * Ensambla el registro 4C con un mismo DataSource
 * para el repositorio y el gestor de transacciones.
 *
 * No es un bean de Spring y no habilita endpoints.
 */
public final class Sigi4cRegistrationAssembly {

    private final JdbcTransactionManager transactionManager;
    private final InternalRequestCommandService service;

    public Sigi4cRegistrationAssembly(
            Sigi4cDataSourceConfiguration.Pools pools,
            OwnResourceAccess access,
            InternalRequestMapper mapper) {

        this(Objects.requireNonNull(pools, "pools").register(),
                access, mapper);
    }

    // Constructor para pruebas locales sin Oracle.
    Sigi4cRegistrationAssembly(
            DataSource registrationDataSource,
            OwnResourceAccess access,
            InternalRequestMapper mapper) {

        DataSource datasource = Objects.requireNonNull(
                registrationDataSource, "registrationDataSource");

        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(mapper, "mapper");

        var repository = new Sigi4cInternalRequestCommandAdapter(
                new JdbcTemplate(datasource));

        this.transactionManager =
                new JdbcTransactionManager(datasource);

        var target = new InternalRequestCommandService(
                repository,
                access,
                mapper,
                transactionManager);
        var proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice((MethodInterceptor) call -> {
            Sigi4cOperationalAccreditation.requireIndependentBoundary();
            return call.proceed();
        });
        this.service = (InternalRequestCommandService) proxy.getProxy();
    }

    public InternalRequestCommandService service() {
        return service;
    }

    // Acceso de paquete para comprobar el ensamblaje.
    JdbcTransactionManager transactionManager() {
        return transactionManager;
    }
}
