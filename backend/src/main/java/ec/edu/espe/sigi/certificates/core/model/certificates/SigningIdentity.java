/**
 * Archivo: SigningIdentity.java. Modulo: certificados.
 * Material de firma electronica descifrado en memoria para sellar un PDF; nunca se persiste ni se expone.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import java.security.Key;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public record SigningIdentity(String alias, String holder, PrivateKey privateKey,
                              List<X509Certificate> chain) {

    public SigningIdentity {
        if (alias == null || alias.isBlank() || holder == null || holder.isBlank()) {
            throw new IllegalArgumentException("Invalid signing identity.");
        }
        Objects.requireNonNull(privateKey, "privateKey");
        if (chain == null || chain.isEmpty()) {
            throw new IllegalArgumentException("Invalid signing certificate chain.");
        }
        chain = List.copyOf(chain);
    }

    public String signatureAlgorithm() {
        return signatureAlgorithm(privateKey);
    }

    public static String signatureAlgorithm(Key key) {
        String algorithm = key.getAlgorithm().toUpperCase(Locale.ROOT);
        if ("RSA".equals(algorithm)) {
            return "SHA256withRSA";
        }
        if ("EC".equals(algorithm) || "ECDSA".equals(algorithm)) {
            return "SHA256withECDSA";
        }
        throw new IllegalArgumentException("Unsupported signing key algorithm.");
    }
}
