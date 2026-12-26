/**
 * Archivo: CertificateDocumentMapper.java. Modulo: certificados.
 * Reutiliza el DTO de seguimiento para preparar metadatos de un certificado existente.
 * Rechaza estados incompatibles; no consulta, emite ni selecciona un firmante.
 */
package ec.edu.espe.sigi.certificates.core.mapper.certificates;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import org.mapstruct.BeforeMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public abstract class CertificateDocumentMapper {

    @Mapping(target = "certificateId", source = "certificate.certificateId")
    @Mapping(target = "identifier", source = "certificate.identifier")
    @Mapping(target = "issuedAt", source = "certificate.issuedAt")
    public abstract CertificateDocumentMetadata toMetadata(InternalRequestResponseDTO request);

    @BeforeMapping
    protected void requireIssuedCertificate(InternalRequestResponseDTO request) {
        if (request == null || !"EMITIDA".equals(request.status()) || request.certificate() == null) {
            throw new IllegalArgumentException("Existing issued certificate metadata is required.");
        }
    }
}
