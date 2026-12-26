/**
 * Archivo: InternalRequestMapper.java. Modulo: certificados.
 * Convierte la proyeccion en el contrato REST y explicita la zona de negocio.
 */
package ec.edu.espe.sigi.certificates.core.mapper.requests;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestRow;
import org.mapstruct.Mapper;
import org.springframework.beans.factory.annotation.Value;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

@Mapper(componentModel = "spring")
public abstract class InternalRequestMapper {

    private ZoneId businessZone;

    @Value("${spring.jackson.time-zone}")
    void configureBusinessZone(String zone) {
        businessZone = ZoneId.of(zone);
    }

    public abstract InternalRequestResponseDTO toResponse(InternalRequestRow row);

    protected OffsetDateTime toBusinessOffset(LocalDateTime timestamp) {
        return timestamp == null ? null : timestamp.atZone(businessZone).toOffsetDateTime();
    }
}
