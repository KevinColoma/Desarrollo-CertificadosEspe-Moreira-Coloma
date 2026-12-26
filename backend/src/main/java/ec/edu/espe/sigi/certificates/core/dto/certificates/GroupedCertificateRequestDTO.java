/**
 * Archivo: GroupedCertificateRequestDTO.java. Modulo: certificados.
 * Solo IDs de participaciones; identidad, contenido y fecha los resuelve el servidor.
 */
package ec.edu.espe.sigi.certificates.core.dto.certificates;

import java.util.List;

public record GroupedCertificateRequestDTO(List<Long> participationIds) {}
