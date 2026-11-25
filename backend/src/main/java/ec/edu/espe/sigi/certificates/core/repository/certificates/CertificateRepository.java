/**
 * Archivo: CertificateRepository.java.
 * Modulo: certificados.
 * Que hace: acceso a datos de la tabla CERTIFICADOS.CERTIFICATE.
 * Descripcion: todas las consultas de negocio filtran por estado de registro activo.
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import ec.edu.espe.sigi.certificates.core.model.audit.RecordStatus;
import ec.edu.espe.sigi.certificates.core.model.certificates.Certificate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;


public interface CertificateRepository extends JpaRepository<Certificate, Long> {

    List<Certificate> findByAuditRecordStatusOrderByIdDesc(RecordStatus recordStatus);

    Optional<Certificate> findByIdAndAuditRecordStatus(Long id, RecordStatus recordStatus);

    boolean existsByCodeAndAuditRecordStatus(String code, RecordStatus recordStatus);
}
