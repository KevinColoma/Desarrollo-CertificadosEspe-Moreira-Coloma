/**
 * Archivo: CertificateSigner.java. Modulo: certificados.
 * Datos de la constancia visual de firma y del firmante institucional asociado al documento.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import java.time.OffsetDateTime;
import java.util.Objects;

public record CertificateSigner(String name, String role, OffsetDateTime signedAt, Long directorSignerId) {

    public CertificateSigner {
        if (name == null || name.isBlank() || name.codePointCount(0, name.length()) > 160) {
            throw new IllegalArgumentException("Invalid certificate signer name.");
        }
        if (role == null || role.isBlank() || role.codePointCount(0, role.length()) > 120) {
            throw new IllegalArgumentException("Invalid certificate signer role.");
        }
        Objects.requireNonNull(signedAt, "signedAt");
        if (directorSignerId != null && directorSignerId <= 0) {
            throw new IllegalArgumentException("Invalid certificate signer id.");
        }
    }

    public CertificateSigner(String name, String role, OffsetDateTime signedAt) {
        this(name, role, signedAt, null);
    }
}
