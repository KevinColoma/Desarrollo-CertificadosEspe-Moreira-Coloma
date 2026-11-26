/**
 * Archivo: CertificateService.java.
 * Modulo: certificados.
 * Que hace: contiene las reglas de negocio del CRUD de certificados.
 * Descripcion: gestiona transacciones, auditoria y borrado logico.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateRequestDTO;
import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateMapper;
import ec.edu.espe.sigi.certificates.core.model.audit.Audit;
import ec.edu.espe.sigi.certificates.core.model.audit.RecordStatus;
import ec.edu.espe.sigi.certificates.core.model.certificates.Certificate;
import ec.edu.espe.sigi.certificates.core.repository.certificates.CertificateRepository;
import ec.edu.espe.sigi.certificates.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;


@Service
@Profile("template-demo")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CertificateService {

    private final CertificateRepository repository;
    private final CertificateMapper mapper;

    public List<CertificateResponseDTO> findAll() {
        return repository.findByAuditRecordStatusOrderByIdDesc(RecordStatus.A)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    public CertificateResponseDTO findById(Long id) {
        return mapper.toResponseDTO(findActive(id));
    }

    @Transactional
    public CertificateResponseDTO create(CertificateRequestDTO requestDTO) {
        if (repository.existsByCodeAndAuditRecordStatus(requestDTO.getCode(), RecordStatus.A)) {
            throw new BusinessException("Ya existe un certificado activo con el codigo indicado.");
        }

        Certificate certificate = mapper.toEntity(requestDTO);
        certificate.setAudit(createAudit());
        return mapper.toResponseDTO(repository.save(certificate));
    }

    @Transactional
    public CertificateResponseDTO update(Long id, CertificateRequestDTO requestDTO) {
        Certificate certificate = findActive(id);

        if (!certificate.getCode().equals(requestDTO.getCode())
                && repository.existsByCodeAndAuditRecordStatus(requestDTO.getCode(), RecordStatus.A)) {
            throw new BusinessException("Ya existe un certificado activo con el codigo indicado.");
        }

        mapper.updateEntity(requestDTO, certificate);
        certificate.getAudit().setUpdatedBy(currentUser());
        certificate.getAudit().setUpdatedAt(Instant.now());
        return mapper.toResponseDTO(repository.save(certificate));
    }

    @Transactional
    public void delete(Long id) {
        Certificate certificate = findActive(id);
        certificate.getAudit().setRecordStatus(RecordStatus.I);
        certificate.getAudit().setUpdatedBy(currentUser());
        certificate.getAudit().setUpdatedAt(Instant.now());
        repository.save(certificate);
    }

    private Certificate findActive(Long id) {
        return repository.findByIdAndAuditRecordStatus(id, RecordStatus.A)
                .orElseThrow(() -> new ResourceNotFoundException("Certificado no encontrado: " + id));
    }

    private Audit createAudit() {
        Audit audit = new Audit();
        audit.setCreatedBy(currentUser());
        audit.setCreatedAt(Instant.now());
        audit.setRecordStatus(RecordStatus.A);
        return audit;
    }

    private String currentUser() {
        String username = SecurityUtils.getUsername();
        return username != null && !username.isBlank() ? username : "system";
    }
}
