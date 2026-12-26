/**
 * Archivo: CertificateSigner.java. Modulo: certificados.
 * Datos de la constancia visual de firma de la copia de laboratorio; no es firma electronica.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import java.time.OffsetDateTime;
import java.util.Objects;

public record CertificateSigner(String name, String role, OffsetDateTime signedAt) {

    public CertificateSigner {
        if (name == null || name.isBlank() || name.codePointCount(0, name.length()) > 160) {
            throw new IllegalArgumentException("Invalid certificate signer name.");
        }
        if (role == null || role.isBlank() || role.codePointCount(0, role.length()) > 120) {
            throw new IllegalArgumentException("Invalid certificate signer role.");
        }
        Objects.requireNonNull(signedAt, "signedAt");
    }
}
