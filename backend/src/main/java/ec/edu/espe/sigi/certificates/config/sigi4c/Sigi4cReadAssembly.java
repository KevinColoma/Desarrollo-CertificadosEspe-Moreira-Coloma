package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapper;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.interceptor.TransactionProxyFactoryBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.util.Objects;
import java.util.Properties;

/**
 * Ensambla seguimiento solo con RO y un proxy transaccional local.
 * No es configuracion Spring ni publica beans o endpoints.
 */
public final class Sigi4cReadAssembly {

    private final JdbcTransactionManager transactionManager;
    private final InternalRequestQueryService service;

    public Sigi4cReadAssembly(Sigi4cDataSourceConfiguration.Pools pools,
                             OwnResourceAccess access, InternalRequestMapper mapper) {
        this(Objects.requireNonNull(pools, "pools").read(), access, mapper);
    }

    // Solo pruebas locales: no sustituir Pools.read() por un DataSource arbitrario en el host.
    Sigi4cReadAssembly(DataSource readDataSource, OwnResourceAccess access, InternalRequestMapper mapper) {
        DataSource read = Objects.requireNonNull(readDataSource, "readDataSource");
        var repository = new Sigi4cInternalRequestReadRepository(new Sigi4cInternalRequestReadAdapter(read));
        var target = new InternalRequestQueryService(repository,
                Objects.requireNonNull(access, "access"), Objects.requireNonNull(mapper, "mapper"));
        transactionManager = new JdbcTransactionManager(read);

        var attributes = new Properties();
        attributes.setProperty("list", "PROPAGATION_REQUIRES_NEW,ISOLATION_READ_COMMITTED,readOnly");
        attributes.setProperty("detail", "PROPAGATION_REQUIRES_NEW,ISOLATION_READ_COMMITTED,readOnly");

        var proxy = new TransactionProxyFactoryBean();
        proxy.setTarget(target);
        proxy.setProxyTargetClass(true);
        proxy.setTransactionManager(transactionManager);
        proxy.setTransactionAttributes(attributes);
        proxy.setPreInterceptors(new Object[]{(MethodInterceptor) invocation -> {
            // Un gestor local no puede suspender recursos administrados por otro gestor.
            // Rechazar la composicion accidental en vez de participar en una transaccion ajena.
            if (TransactionSynchronizationManager.isActualTransactionActive()
                    || TransactionSynchronizationManager.isSynchronizationActive()) {
                throw new IllegalTransactionStateException(
                        "SIGI4C read assembly requires an independent transaction boundary.");
            }
            return invocation.proceed();
        }});
        proxy.afterPropertiesSet();
        service = (InternalRequestQueryService) Objects.requireNonNull(proxy.getObject());
    }

    public InternalRequestQueryService service() {
        return service;
    }

    // Inspeccion del ensamblaje en pruebas; nunca se registra como gestor JPA global.
    JdbcTransactionManager transactionManager() {
        return transactionManager;
    }
}
