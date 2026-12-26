/**
 * Archivo: InternalCertificateIssuanceRepository.java. Modulo: certificados.
 * DML JDBC para la emision inmediata de solicitudes internas en CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;

@Repository
public class InternalCertificateIssuanceRepository {

    private final JdbcTemplate jdbc;

    public InternalCertificateIssuanceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean hasConsistentTarget(long owner, long participation) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.PARTICIPACION p
                LEFT JOIN CERTIFICADOS.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = p.id_proyecto
                LEFT JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = p.id_actividad
                WHERE p.id_persona = ? AND p.id_participacion = ? AND (
                  (p.id_proyecto IS NOT NULL AND p.id_actividad IS NULL AND pr.nombre IS NOT NULL)
                  OR (p.id_proyecto IS NULL AND p.id_actividad IS NOT NULL AND a.nombre IS NOT NULL AND (
                    (a.categoria = 'LIBRO' AND EXISTS (SELECT 1 FROM CERTIFICADOS.LIBRO x
                        WHERE x.id_actividad = a.id_actividad))
                    OR (a.categoria = 'PUBLICACION' AND EXISTS (SELECT 1 FROM CERTIFICADOS.PUBLICACION x
                        WHERE x.id_actividad = a.id_actividad))
                    OR (a.categoria = 'GRUPO' AND EXISTS (SELECT 1 FROM CERTIFICADOS.GRUPO_INVESTIGACION x
                        WHERE x.id_actividad = a.id_actividad))
                    OR (a.categoria = 'RED' AND EXISTS (SELECT 1 FROM CERTIFICADOS.RED_INVESTIGACION x
                        WHERE x.id_actividad = a.id_actividad))
                  ))
                )
                """, Long.class, owner, participation);
        return count != null && count == 1L;
    }

    public void insertCertificate(long requestId, String identifier, LocalDateTime issuedAt) {
        int inserted = jdbc.update("""
                INSERT INTO CERTIFICADOS.CERTIFICADO
                    (id_solicitud, identificador, fecha_emision, id_director_firmante)
                SELECT ?, ?, ?, id_director_firmante FROM CERTIFICADOS.DIRECTOR_FIRMANTE
                WHERE estado = 'ACTIVO'
                """, requestId, identifier, Timestamp.valueOf(issuedAt));
        if (inserted != 1) {
            throw new IllegalStateException("No existe un director firmante activo para emitir el certificado.");
        }
    }

    public void markIssued(long owner, long requestId) {
        int updated = jdbc.update("""
                UPDATE CERTIFICADOS.SOLICITUD_CERTIFICADO SET estado = 'EMITIDA'
                WHERE id_solicitud = ? AND id_persona = ? AND id_caso IS NULL AND estado = 'REGISTRADA'
                """, requestId, owner);
        if (updated != 1) {
            throw new IllegalStateException("No se pudo actualizar el estado de la solicitud emitida.");
        }
    }
}
