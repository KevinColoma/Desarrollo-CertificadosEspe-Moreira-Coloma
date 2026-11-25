/**
 * Archivo: CertificateStatus.java.
 * Modulo: certificados.
 * Que hace: define el estado de negocio de un certificado.
 * Descripcion: se persiste como texto y es independiente del estado de registro.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;


public enum CertificateStatus {
    ACTIVE,
    REVOKED
}
