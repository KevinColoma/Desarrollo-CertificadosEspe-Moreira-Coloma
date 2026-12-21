package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.interceptor.TransactionProxyFactoryBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.util.Objects;
import java.util.Properties;

/** Ensamblaje explicito de identidad RO. No registra beans, gestores globales ni endpoints. */
public final class Sigi4cIdentityReadAssembly {

    private final JdbcTransactionManager transactionManager;
    private final PersonIdentityReader reader;

    public Sigi4cIdentityReadAssembly(Sigi4cDataSourceConfiguration.Pools pools) {
        this(Objects.requireNonNull(pools, "pools").read());
    }

    // Solo pruebas locales con datasource sintetico, nunca una seleccion de destino del host.
    Sigi4cIdentityReadAssembly(DataSource readDataSource) {
        var read = Objects.requireNonNull(readDataSource, "readDataSource");
        transactionManager = new JdbcTransactionManager(read);
        var attributes = new Properties();
        attributes.setProperty("findById", "PROPAGATION_REQUIRES_NEW,ISOLATION_READ_COMMITTED,readOnly");
        var proxy = new TransactionProxyFactoryBean();
        proxy.setTarget(new Sigi4cIdentityReadAdapter(read));
        proxy.setTransactionManager(transactionManager);
        proxy.setTransactionAttributes(attributes);
        proxy.setPreInterceptors(new Object[]{(MethodInterceptor) call -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()
                    || TransactionSynchronizationManager.isSynchronizationActive()) {
                throw new IllegalTransactionStateException(
                        "SIGI4C identity requires an independent transaction boundary.");
            }
            return call.proceed();
        }});
        proxy.afterPropertiesSet();
        reader = (PersonIdentityReader) Objects.requireNonNull(proxy.getObject());
    }

    public PersonIdentityReader reader() {
        return reader;
    }

    JdbcTransactionManager transactionManager() {
        return transactionManager;
    }
}
