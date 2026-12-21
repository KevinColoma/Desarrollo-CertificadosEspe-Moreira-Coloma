/**
 * Archivo: IdentityPermission.java. Modulo: certificados.
 * Define autoridades de aplicacion independientes de los roles registrados.
 */
package ec.edu.espe.sigi.certificates.core.model.identity;

public enum IdentityPermission {
    VIEW_OWN_CONTEXT,
    VIEW_OWN_PARTICIPATIONS,
    VIEW_OWN_INTERNAL_REQUESTS,
    CREATE_OWN_INTERNAL_REQUEST,
    GENERATE_OWN_GROUPED_CERTIFICATE
}
