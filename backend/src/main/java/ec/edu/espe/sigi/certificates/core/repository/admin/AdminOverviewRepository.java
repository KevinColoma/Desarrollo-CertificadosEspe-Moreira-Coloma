/**
 * Archivo: AdminOverviewRepository.java. Modulo: certificados.
 * Consultas de contadores KPI y datos tecnicos del esquema CERTIFICADOS para el resumen administrativo.
 */
package ec.edu.espe.sigi.certificates.core.repository.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.OverviewDTO.Counters;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Repository
public class AdminOverviewRepository {

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public AdminOverviewRepository(DataSource dataSource) {
        this.dataSource = dataSource;
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public Counters counters(long pendingSignatures) {
        return new Counters(
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.USUARIO"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.USUARIO WHERE estado = 'ACTIVO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.USUARIO WHERE estado = 'INACTIVO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.USUARIO WHERE estado = 'BLOQUEADO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.USUARIO WHERE requiere_cambio_clave = 1 AND estado = 'ACTIVO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.ROL"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.PERMISO WHERE estado = 'ACTIVO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.PERSONA"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.PROYECTO_INVESTIGACION"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.ACTIVIDAD_CERTIFICABLE"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.PARTICIPACION"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.SOLICITUD_CERTIFICADO"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.SOLICITUD_CERTIFICADO WHERE id_caso IS NULL"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.SOLICITUD_CERTIFICADO WHERE id_caso IS NOT NULL"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.CERTIFICADO"),
                pendingSignatures,
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.CASO_ADMINISTRATIVO WHERE estado <> 'CERRADO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.CASO_ADMINISTRATIVO WHERE estado = 'CERRADO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.CATALOGO_ITEM WHERE estado = 'ACTIVO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.RESPALDO WHERE estado = 'GENERADO'"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.AUDITORIA"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.AUDITORIA WHERE TRUNC(fecha) = TRUNC(SYSDATE)"),
                scalar("SELECT COUNT(*) FROM CERTIFICADOS.CERTIFICADO_GRUPAL")
        );
    }

    public LocalDateTime serverTime() {
        Timestamp value = jdbc.queryForObject("SELECT LOCALTIMESTAMP FROM DUAL", Timestamp.class);
        return value == null ? LocalDateTime.now(ZoneId.of("America/Guayaquil")) : value.toLocalDateTime();
    }

    public String databaseProduct() {
        try (var connection = dataSource.getConnection()) {
            var metadata = connection.getMetaData();
            return metadata.getDatabaseProductName() + " " + metadata.getDatabaseProductVersion();
        } catch (SQLException failure) {
            return "Oracle";
        }
    }

    private long scalar(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}
