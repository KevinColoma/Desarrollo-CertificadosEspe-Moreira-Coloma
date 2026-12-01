/**
 * Archivo: IdentityPersistenceConfig.java. Modulo: certificados.
 * Limita el registro JPA a identidad e investigacion en TESIS_ESPE.
 */
package ec.edu.espe.sigi.certificates.config;

import ec.edu.espe.sigi.certificates.core.model.identity.Person;
import ec.edu.espe.sigi.certificates.core.model.research.Participation;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonRepository;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationQueryRepository;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@Configuration(proxyBeanMethods = false)
@EntityScan(basePackageClasses = {Person.class, Participation.class})
@EnableJpaRepositories(basePackageClasses = {PersonRepository.class, ParticipationQueryRepository.class})
public class IdentityPersistenceConfig {
}
