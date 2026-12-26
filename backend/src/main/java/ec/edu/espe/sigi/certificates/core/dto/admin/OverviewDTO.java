/**
 * Archivo: OverviewDTO.java. Modulo: certificados.
 * Contratos del resumen administrativo: estado del sistema y contadores KPI.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record OverviewDTO(SystemInfo system, Counters counters) {

    public record SystemInfo(String schemaName, String database, LocalDateTime serverTime, String timeZone,
                             String dateFormat, String sessionTimeout, String activeTemplateCode,
                             String activeTemplateVersion, String signerName, String signerPosition,
                             LocalDate signerStartDate) {
    }

    public record Counters(long totalUsers, long activeUsers, long inactiveUsers, long blockedUsers,
                           long pendingPasswordChange, long totalRoles, long totalPermissions, long totalPersons,
                           long totalProjects, long totalActivities, long totalParticipations,
                           long totalRequests, long internalRequests, long externalRequests,
                           long issuedCertificates, long pendingSignatures, long openCases, long closedCases,
                           long totalCatalogItems, long totalBackups, long auditEvents,
                           long auditEventsToday, long totalGroupedCertificates) {
    }
}
