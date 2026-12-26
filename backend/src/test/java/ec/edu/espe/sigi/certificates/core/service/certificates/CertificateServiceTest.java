package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateRequestDTO;
import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateResponseDTO;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateMapper;
import ec.edu.espe.sigi.certificates.core.model.audit.Audit;
import ec.edu.espe.sigi.certificates.core.model.audit.RecordStatus;
import ec.edu.espe.sigi.certificates.core.model.certificates.Certificate;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateStatus;
import ec.edu.espe.sigi.certificates.core.repository.certificates.CertificateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Archivo: CertificateServiceTest.java.
 * Modulo: certificados.
 * Que hace: prueba las reglas principales del servicio de certificados.
 * Descripcion: usa mocks para validar creacion y borrado logico sin depender de Oracle.
 */
@ExtendWith(MockitoExtension.class)
class CertificateServiceTest {

    @Mock
    private CertificateRepository repository;

    @Mock
    private CertificateMapper mapper;

    @InjectMocks
    private CertificateService service;

    @Test
    void shouldCreateCertificateWithAudit() {
        CertificateRequestDTO request = request();
        Certificate entity = new Certificate();
        CertificateResponseDTO response = new CertificateResponseDTO();
        response.setCode("CERT-001");

        when(repository.existsByCodeAndAuditRecordStatus("CERT-001", RecordStatus.A)).thenReturn(false);
        when(mapper.toEntity(request)).thenReturn(entity);
        when(repository.save(any(Certificate.class))).thenReturn(entity);
        when(mapper.toResponseDTO(entity)).thenReturn(response);

        CertificateResponseDTO result = service.create(request);

        assertNotNull(entity.getAudit());
        assertEquals(RecordStatus.A, entity.getAudit().getRecordStatus());
        assertNotNull(entity.getAudit().getCreatedAt());
        assertEquals("CERT-001", result.getCode());
    }

    @Test
    void shouldApplyLogicalDelete() {
        Certificate entity = new Certificate();
        entity.setCode("CERT-001");
        Audit audit = new Audit();
        audit.setRecordStatus(RecordStatus.A);
        audit.setCreatedBy("system");
        audit.setCreatedAt(Instant.now());
        entity.setAudit(audit);

        when(repository.findByIdAndAuditRecordStatus(1L, RecordStatus.A)).thenReturn(Optional.of(entity));
        when(repository.save(entity)).thenReturn(entity);

        service.delete(1L);

        assertEquals(RecordStatus.I, entity.getAudit().getRecordStatus());
        verify(repository).save(entity);
    }

    private CertificateRequestDTO request() {
        CertificateRequestDTO request = new CertificateRequestDTO();
        request.setCode("CERT-001");
        request.setName("Certificado de prueba");
        request.setDescription("Descripcion");
        request.setStatus(CertificateStatus.ACTIVE);
        return request;
    }
}
