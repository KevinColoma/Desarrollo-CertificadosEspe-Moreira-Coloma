/**
 * Archivo: Sigi4cPortfolioReadAssembly.java. Modulo: certificados.
 * Ensambla el portafolio nativo con una fabrica JPA privada y transacciones RO explicitas.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationReadQueries;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationReadQueriesImpl;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationReadSchema;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import jakarta.persistence.EntityManagerFactory;
import org.aopalliance.intercept.MethodInterceptor;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.support.PersistenceExceptionTranslationInterceptor;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.interceptor.TransactionProxyFactoryBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Objects;
import java.util.Properties;

/** No registra beans ni reemplaza JPA del host. El propietario debe cerrar este ensamblaje. */
public final class Sigi4cPortfolioReadAssembly implements AutoCloseable {

    private final LocalContainerEntityManagerFactoryBean factoryBean;
    private final EntityManagerFactory factory;
    private final JpaTransactionManager transactionManager;
    private final ParticipationQueryService service;

    public Sigi4cPortfolioReadAssembly(Sigi4cDataSourceConfiguration.Pools pools,
                                      OwnResourceAccess access, ParticipationRowMapper mapper) {
        this(Objects.requireNonNull(pools, "pools").read(), access, mapper, OracleDialect.class, null);
    }

    // Solo pruebas locales: dialecto/inspector no son opciones HTTP ni propiedades del host.
    Sigi4cPortfolioReadAssembly(DataSource read, OwnResourceAccess access, ParticipationRowMapper mapper,
                               Class<? extends Dialect> dialect, StatementInspector inspector) {
        Objects.requireNonNull(read, "read");
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(dialect, "dialect");
        factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setPersistenceUnitName("sigi4c-portfolio-read");
        factoryBean.setDataSource(read);
        // Lista vacia explicita: sin escaneo, entidades historicas ni orm.xml implicito.
        factoryBean.setManagedTypes(PersistenceManagedTypes.of());
        factoryBean.setMappingResources();
        factoryBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        var properties = new HashMap<String, Object>();
        properties.put("hibernate.dialect", dialect.getName());
        properties.put("hibernate.boot.allow_jdbc_metadata_access", false);
        properties.put("hibernate.hbm2ddl.auto", "none");
        properties.put("jakarta.persistence.schema-generation.database.action", "none");
        properties.put("jakarta.persistence.schema-generation.scripts.action", "none");
        if (inspector != null) {
            properties.put("hibernate.session_factory.statement_inspector", inspector);
        }
        factoryBean.setJpaPropertyMap(properties);
        try {
            // Inicializacion sincrona, NO una fabrica perezosa. La politica anterior evita metadata/DDL JDBC.
            factoryBean.afterPropertiesSet();
            factory = Objects.requireNonNull(factoryBean.getObject());
            transactionManager = new JpaTransactionManager(factory);
            var queries = new ParticipationReadQueriesImpl(
                    SharedEntityManagerCreator.createSharedEntityManager(factory), mapper, ParticipationReadSchema.SIGI4C);
            // Equivalente local a la traduccion Spring Data, sin registrar un repositorio del host.
            var repositoryProxy = new ProxyFactory(queries);
            repositoryProxy.addAdvice(new PersistenceExceptionTranslationInterceptor(transactionManager.getJpaDialect()));
            var proxy = new TransactionProxyFactoryBean();
            proxy.setTarget(new ParticipationQueryService((ParticipationReadQueries) repositoryProxy.getProxy(), access));
            proxy.setProxyTargetClass(true);
            proxy.setTransactionManager(transactionManager);
            var attributes = new Properties();
            attributes.setProperty("list", "PROPAGATION_REQUIRES_NEW,readOnly");
            attributes.setProperty("detail", "PROPAGATION_REQUIRES_NEW,readOnly");
            proxy.setTransactionAttributes(attributes);
            proxy.setPreInterceptors(new Object[]{(MethodInterceptor) call -> {
                if (TransactionSynchronizationManager.isActualTransactionActive()
                        || TransactionSynchronizationManager.isSynchronizationActive()) {
                    throw new IllegalTransactionStateException(
                            "SIGI4C portfolio requires an independent transaction boundary.");
                }
                return call.proceed();
            }});
            proxy.afterPropertiesSet();
            service = (ParticipationQueryService) Objects.requireNonNull(proxy.getObject());
        } catch (RuntimeException | Error failure) {
            try {
                factoryBean.destroy();
            } catch (RuntimeException | Error closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    public ParticipationQueryService service() {
        return service;
    }

    // Inspeccion de las fronteras solo desde las pruebas del paquete, no exposicion global como beans.
    EntityManagerFactory factory() {
        return factory;
    }

    JpaTransactionManager transactionManager() {
        return transactionManager;
    }

    @Override
    public void close() {
        if (factory.isOpen()) {
            factoryBean.destroy();
        }
    }
}
