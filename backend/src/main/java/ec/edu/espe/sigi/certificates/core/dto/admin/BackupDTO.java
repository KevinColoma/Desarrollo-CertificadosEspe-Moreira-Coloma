/**
 * Archivo: BackupDTO.java. Modulo: certificados.
 * Contratos del modulo de respaldo logico del sistema.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDateTime;

public record BackupDTO(long id, String fileName, long sizeBytes, LocalDateTime generatedAt,
                        String username, String status, String observation) {
}
