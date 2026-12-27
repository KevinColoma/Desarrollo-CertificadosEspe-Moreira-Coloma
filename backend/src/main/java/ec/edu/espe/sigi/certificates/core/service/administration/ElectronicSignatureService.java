/**
 * Archivo: ElectronicSignatureService.java. Modulo: certificados.
 * Valida archivos PKCS#12 del firmante, extrae sus metadatos y los cifra en reposo con AES-GCM.
 * La clave y la contrasena del .p12 nunca se registran en logs ni se devuelven por la API.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.model.certificates.SigningIdentity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.naming.InvalidNameException;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;
import javax.security.auth.x500.X500Principal;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

@Service
public class ElectronicSignatureService {

    static final int MAX_P12_BYTES = 1_048_576;
    private static final int MAX_PASSWORD_LENGTH = 200;
    private static final int MASTER_KEY_BYTES = 32;
    private static final int MAX_CHAIN_LENGTH = 10;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final byte[] AAD = "SIGI-DIRECTOR-FIRMANTE-P12".getBytes(StandardCharsets.US_ASCII);
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final String NO_KEY_MESSAGE =
            "El archivo .p12 no contiene una clave privada con su certificado asociado.";
    private static final String INVALID_KEY_PAIR_MESSAGE =
            "La clave privada del archivo .p12 no coincide con su certificado o usa un algoritmo no soportado.";
    private static final String NOT_CONFIGURED_MESSAGE =
            "La firma electrónica no está habilitada: configura APP_SIGNER_MASTER_KEY "
                    + "(clave AES-256 de 32 bytes en base64) en el entorno.";

    private final SecretKey masterKey;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public ElectronicSignatureService(@Value("${app.signature.master-key:}") String masterKeyBase64,
                                      Clock clock) {
        this.masterKey = parseMasterKey(masterKeyBase64);
        this.clock = clock;
    }

    public boolean isConfigured() {
        return masterKey != null;
    }

    public StoredP12 store(byte[] p12, char[] password) {
        if (!isConfigured()) {
            throw new BusinessException(NOT_CONFIGURED_MESSAGE);
        }
        P12Info info = inspect(p12, password);
        byte[] archive = encrypt(p12);
        byte[] passwordBytes = encodePassword(password);
        try {
            return new StoredP12(archive, encrypt(passwordBytes), info);
        } finally {
            Arrays.fill(passwordBytes, (byte) 0);
        }
    }

    public SigningIdentity load(byte[] encryptedArchive, byte[] encryptedPassword) {
        return loadAt(encryptedArchive, encryptedPassword, clock.instant());
    }

    /**
     * Carga la firma validando la vigencia del certificado en la fecha de firma del documento.
     * Permite regenerar un documento firmado historicamente aunque el .p12 haya vencido despues.
     */
    public SigningIdentity loadForSigning(byte[] encryptedArchive, byte[] encryptedPassword, Instant signingTime) {
        return loadAt(encryptedArchive, encryptedPassword, signingTime == null ? clock.instant() : signingTime);
    }

    private SigningIdentity loadAt(byte[] encryptedArchive, byte[] encryptedPassword, Instant validityReference) {
        if (!isConfigured()) {
            throw new IllegalStateException("La firma electrónica no está configurada.");
        }
        if (encryptedArchive == null || encryptedPassword == null) {
            throw new IllegalArgumentException("Missing electronic signature material.");
        }
        byte[] archive = decrypt(encryptedArchive);
        byte[] passwordBytes = decrypt(encryptedPassword);
        char[] password = decodePassword(passwordBytes);
        Arrays.fill(passwordBytes, (byte) 0);
        try {
            KeyStore keyStore = loadKeyStore(archive, password);
            KeyEntry entry = selectKeyEntry(keyStore, password);
            validateKeyPair(entry.privateKey(), entry.chain().get(0));
            validateValidity(entry.chain().get(0), validityReference);
            X509Certificate leaf = entry.chain().get(0);
            return new SigningIdentity(entry.alias(), commonName(leaf.getSubjectX500Principal()),
                    entry.privateKey(), entry.chain());
        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(archive, (byte) 0);
        }
    }

    P12Info inspect(byte[] p12, char[] password) {
        validateUpload(p12, password);
        KeyStore keyStore = loadKeyStore(p12, password);
        KeyEntry entry = selectKeyEntry(keyStore, password);
        X509Certificate leaf = entry.chain().get(0);
        validateKeyPair(entry.privateKey(), leaf);
        validateValidity(leaf, clock.instant());
        validateKeyUsage(leaf);
        validateChain(entry.chain());
        return new P12Info(truncate(entry.alias(), 150),
                truncate(commonName(leaf.getSubjectX500Principal()), 300),
                truncate(commonName(leaf.getIssuerX500Principal()), 300),
                leaf.getSerialNumber().toString(16).toUpperCase(Locale.ROOT),
                fingerprint(leaf), localDate(leaf.getNotBefore()), localDate(leaf.getNotAfter()));
    }

    private static void validateUpload(byte[] p12, char[] password) {
        if (p12 == null || p12.length == 0 || p12.length > MAX_P12_BYTES) {
            throw new BusinessException("La firma electrónica debe ser un archivo .p12 de máximo 1 MB.");
        }
        if (password == null || password.length == 0) {
            throw new BusinessException("Indica la contraseña del archivo .p12.");
        }
        if (password.length > MAX_PASSWORD_LENGTH) {
            throw new BusinessException("La contraseña del archivo .p12 es demasiado larga.");
        }
    }

    private static KeyStore loadKeyStore(byte[] p12, char[] password) {
        try {
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(new ByteArrayInputStream(p12), password);
            return keyStore;
        } catch (IOException | GeneralSecurityException invalid) {
            throw new BusinessException("No se pudo abrir el archivo .p12. "
                    + "Verifica que sea un PKCS#12 válido y que la contraseña sea correcta.");
        }
    }

    private static KeyEntry selectKeyEntry(KeyStore keyStore, char[] password) {
        for (String alias : sortedAliases(keyStore)) {
            KeyEntry entry = keyEntry(keyStore, alias, password);
            if (entry != null) {
                return entry;
            }
        }
        throw new BusinessException(NO_KEY_MESSAGE);
    }

    private static List<String> sortedAliases(KeyStore keyStore) {
        try {
            return Collections.list(keyStore.aliases()).stream().sorted().toList();
        } catch (GeneralSecurityException invalid) {
            throw new BusinessException(NO_KEY_MESSAGE);
        }
    }

    private static KeyEntry keyEntry(KeyStore keyStore, String alias, char[] password) {
        try {
            if (!keyStore.isKeyEntry(alias)) {
                return null;
            }
            Key key = keyStore.getKey(alias, password);
            if (!(key instanceof PrivateKey privateKey)) {
                return null;
            }
            List<X509Certificate> chain = certificateChain(keyStore, alias);
            return chain.isEmpty() ? null : new KeyEntry(alias, privateKey, chain);
        } catch (GeneralSecurityException invalid) {
            return null;
        }
    }

    private static List<X509Certificate> certificateChain(KeyStore keyStore, String alias)
            throws GeneralSecurityException {
        Certificate[] raw = keyStore.getCertificateChain(alias);
        if (raw == null || raw.length == 0) {
            Certificate single = keyStore.getCertificate(alias);
            raw = single == null ? new Certificate[0] : new Certificate[]{single};
        }
        if (raw.length > MAX_CHAIN_LENGTH) {
            return List.of();
        }
        List<X509Certificate> chain = new ArrayList<>(raw.length);
        for (Certificate certificate : raw) {
            if (!(certificate instanceof X509Certificate x509)) {
                return List.of();
            }
            chain.add(x509);
        }
        return chain;
    }

    private static void validateKeyPair(PrivateKey privateKey, X509Certificate certificate) {
        try {
            byte[] probe = "SIGI-KEY-CHECK".getBytes(StandardCharsets.US_ASCII);
            String algorithm = SigningIdentity.signatureAlgorithm(privateKey);
            Signature signer = Signature.getInstance(algorithm);
            signer.initSign(privateKey);
            signer.update(probe);
            byte[] signature = signer.sign();
            Signature verifier = Signature.getInstance(algorithm);
            verifier.initVerify(certificate.getPublicKey());
            verifier.update(probe);
            if (!verifier.verify(signature)) {
                throw new BusinessException(INVALID_KEY_PAIR_MESSAGE);
            }
        } catch (GeneralSecurityException | IllegalArgumentException invalid) {
            throw new BusinessException(INVALID_KEY_PAIR_MESSAGE);
        }
    }

    private static void validateValidity(X509Certificate certificate, Instant reference) {
        if (reference.isBefore(certificate.getNotBefore().toInstant())) {
            throw new BusinessException("El certificado de firma electrónica aún no está vigente.");
        }
        if (reference.isAfter(certificate.getNotAfter().toInstant())) {
            throw new BusinessException("El certificado de firma electrónica está vencido.");
        }
    }

    private static void validateKeyUsage(X509Certificate certificate) {
        boolean[] usage = certificate.getKeyUsage();
        if (usage != null && (usage.length == 0 || !usage[0])) {
            throw new BusinessException("El certificado de firma electrónica no permite firmar documentos.");
        }
    }

    private static void validateChain(List<X509Certificate> chain) {
        try {
            for (int index = 0; index < chain.size(); index++) {
                X509Certificate current = chain.get(index);
                X509Certificate issuer = index + 1 < chain.size() ? chain.get(index + 1) : null;
                if (issuer != null) {
                    current.verify(issuer.getPublicKey());
                } else if (current.getSubjectX500Principal().equals(current.getIssuerX500Principal())) {
                    current.verify(current.getPublicKey());
                }
            }
        } catch (GeneralSecurityException invalid) {
            throw new BusinessException("La cadena de certificados del archivo .p12 no es válida.");
        }
    }

    private static String fingerprint(X509Certificate certificate) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
            return HexFormat.of().formatHex(digest).toUpperCase(Locale.ROOT);
        } catch (GeneralSecurityException invalid) {
            throw new BusinessException("No se pudo calcular la huella del certificado de firma electrónica.");
        }
    }

    private static String commonName(X500Principal principal) {
        try {
            for (Rdn rdn : new LdapName(principal.getName()).getRdns()) {
                if ("CN".equalsIgnoreCase(rdn.getType()) && rdn.getValue() != null
                        && !rdn.getValue().toString().isBlank()) {
                    return rdn.getValue().toString();
                }
            }
        } catch (InvalidNameException invalid) {
            // Sin CN legible: se conserva el DN completo como nombre visible.
        }
        return principal.getName();
    }

    private static LocalDate localDate(Date value) {
        return value.toInstant().atZone(ZONE).toLocalDate();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private byte[] encrypt(byte[] plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(AAD);
            byte[] sealed = cipher.doFinal(plaintext);
            byte[] result = new byte[IV_BYTES + sealed.length];
            System.arraycopy(iv, 0, result, 0, IV_BYTES);
            System.arraycopy(sealed, 0, result, IV_BYTES, sealed.length);
            return result;
        } catch (GeneralSecurityException invalid) {
            throw new IllegalStateException("No se pudo cifrar la firma electrónica.", invalid);
        }
    }

    private byte[] decrypt(byte[] payload) {
        if (payload == null || payload.length <= IV_BYTES + TAG_BITS / 8) {
            throw new IllegalStateException("Almacenamiento de firma electrónica inválido.");
        }
        try {
            byte[] iv = Arrays.copyOfRange(payload, 0, IV_BYTES);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(AAD);
            return cipher.doFinal(payload, IV_BYTES, payload.length - IV_BYTES);
        } catch (GeneralSecurityException invalid) {
            throw new IllegalStateException("No se pudo descifrar la firma electrónica.", invalid);
        }
    }

    private static byte[] encodePassword(char[] password) {
        ByteBuffer encoded = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password));
        byte[] bytes = new byte[encoded.remaining()];
        encoded.get(bytes);
        return bytes;
    }

    private static char[] decodePassword(byte[] bytes) {
        try {
            CharBuffer decoded = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
            char[] password = new char[decoded.remaining()];
            decoded.get(password);
            return password;
        } catch (CharacterCodingException invalid) {
            throw new IllegalStateException("Contraseña almacenada de firma electrónica inválida.");
        }
    }

    private static SecretKey parseMasterKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            byte[] key = Base64.getDecoder().decode(raw.trim());
            return key.length == MASTER_KEY_BYTES ? new SecretKeySpec(key, "AES") : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    public record P12Info(String alias, String holder, String issuer, String serial, String fingerprint,
                          LocalDate validFrom, LocalDate validTo) {
    }

    @SuppressWarnings("java:S6218") // Material cifrado: no se compara por contenido.
    public record StoredP12(byte[] encryptedArchive, byte[] encryptedPassword, P12Info info) {
    }

    private record KeyEntry(String alias, PrivateKey privateKey, List<X509Certificate> chain) {
    }
}
