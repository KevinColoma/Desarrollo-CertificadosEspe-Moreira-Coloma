/**
 * Archivo: CertificateMapper.java.
 * Modulo: certificados.
 * Que hace: convierte entre la entidad Certificate y sus DTOs.
 * Descripcion: MapStruct genera la implementacion; la auditoria se gestiona en el servicio.
 */
package ec.edu.espe.sigi.certificates.core.mapper.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateRequestDTO;
import ec.edu.espe.sigi.certificates.core.dto.certificates.CertificateResponseDTO;
import ec.edu.espe.sigi.certificates.core.model.certificates.Certificate;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;


@Mapper(componentModel = "spring")
public interface CertificateMapper {

    @Mapping(target = "createdAt", source = "audit.createdAt")
    @Mapping(target = "updatedAt", source = "audit.updatedAt")
    CertificateResponseDTO toResponseDTO(Certificate certificate);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "audit", ignore = true)
    Certificate toEntity(CertificateRequestDTO requestDTO);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "audit", ignore = true)
    void updateEntity(CertificateRequestDTO requestDTO, @MappingTarget Certificate certificate);
}
