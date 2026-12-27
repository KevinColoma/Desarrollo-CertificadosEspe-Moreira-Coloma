/**
 * Archivo: NotificationCode.java. Modulo: certificados.
 * Tipos de aviso personal por accion del flujo interno, externo y de administracion.
 */
package ec.edu.espe.sigi.certificates.core.model.notifications;

public enum NotificationCode {
    CASE_CREATED,
    CASE_ASSIGNED,
    CASE_STARTED,
    PENDING_SIGNATURE,
    REQUEST_OBSERVED,
    REQUEST_DENIED,
    CLARIFICATION_REGISTERED,
    SIGNED_CERTIFICATE,
    CASE_CLOSED,
    INTERNAL_CERTIFICATE_ISSUED,
    GROUPED_CERTIFICATE_ISSUED,
    ACCOUNT_CREATED,
    ACCOUNT_ROLES_UPDATED,
    ACCOUNT_STATUS_UPDATED,
    ACCOUNT_PASSWORD_RESET
}
