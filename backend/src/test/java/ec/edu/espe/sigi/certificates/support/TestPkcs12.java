/**
 * Archivo: TestPkcs12.java. Modulo: certificados.
 * Genera almacenes PKCS#12 autofirmados efimeros solo para pruebas unitarias (nunca se versionan).
 */
package ec.edu.espe.sigi.certificates.support;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

public final class TestPkcs12 {

    public static final String CLAVE = "ClaveP12*2026";
    public static final String ALIAS = "firmante";
    public static final String HOLDER = "Directora Prueba ESPE";

    private TestPkcs12() {
    }

    public static byte[] valid(Instant reference) {
        return selfSigned("RSA", reference.minus(1, ChronoUnit.DAYS), reference.plus(365, ChronoUnit.DAYS));
    }

    public static byte[] selfSigned(String keyAlgorithm, Instant notBefore, Instant notAfter) {
        try {
            KeyPair pair = keyPair(keyAlgorithm);
            X509Certificate certificate = certificate(pair, keyAlgorithm, notBefore, notAfter);
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(null, CLAVE.toCharArray());
            keyStore.setKeyEntry(ALIAS, pair.getPrivate(), CLAVE.toCharArray(),
                    new Certificate[]{certificate});
            return encode(keyStore);
        } catch (Exception failure) {
            throw new IllegalStateException("No se pudo generar el PKCS#12 de prueba.", failure);
        }
    }

    public static byte[] withKeyUsage(Instant reference, boolean allowsDigitalSignature) {
        try {
            KeyPair pair = keyPair("RSA");
            X500Name name = new X500Name("CN=" + HOLDER + ", O=Universidad de las Fuerzas Armadas ESPE, C=EC");
            ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate());
            var builder = new JcaX509v3CertificateBuilder(name, BigInteger.valueOf(20260002L),
                    Date.from(reference.minus(1, ChronoUnit.DAYS)), Date.from(reference.plus(30, ChronoUnit.DAYS)),
                    name, pair.getPublic());
            builder.addExtension(Extension.keyUsage, true,
                    new KeyUsage(allowsDigitalSignature ? KeyUsage.digitalSignature : KeyUsage.keyEncipherment));
            X509Certificate certificate = new JcaX509CertificateConverter().getCertificate(builder.build(signer));
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(null, CLAVE.toCharArray());
            keyStore.setKeyEntry(ALIAS, pair.getPrivate(), CLAVE.toCharArray(),
                    new Certificate[]{certificate});
            return encode(keyStore);
        } catch (Exception failure) {
            throw new IllegalStateException("No se pudo generar el PKCS#12 de prueba.", failure);
        }
    }

    public static byte[] withMismatchedChain(Instant reference) {
        try {
            KeyPair leafPair = keyPair("RSA");
            KeyPair issuerPair = keyPair("RSA");
            KeyPair wrongIssuerPair = keyPair("RSA");
            X500Name leafName = new X500Name("CN=" + HOLDER + ", O=Universidad de las Fuerzas Armadas ESPE, C=EC");
            X500Name issuerName = new X500Name("CN=Emisor Prueba, O=Universidad de las Fuerzas Armadas ESPE, C=EC");
            Date from = Date.from(reference.minus(1, ChronoUnit.DAYS));
            Date to = Date.from(reference.plus(30, ChronoUnit.DAYS));
            ContentSigner leafSigner = new JcaContentSignerBuilder("SHA256withRSA").build(issuerPair.getPrivate());
            X509Certificate leaf = new JcaX509CertificateConverter().getCertificate(
                    new JcaX509v3CertificateBuilder(issuerName, BigInteger.valueOf(20260003L), from, to,
                            leafName, leafPair.getPublic()).build(leafSigner));
            ContentSigner wrongSigner = new JcaContentSignerBuilder("SHA256withRSA")
                    .build(wrongIssuerPair.getPrivate());
            X509Certificate wrongIssuer = new JcaX509CertificateConverter().getCertificate(
                    new JcaX509v3CertificateBuilder(issuerName, BigInteger.valueOf(20260004L), from, to,
                            issuerName, wrongIssuerPair.getPublic()).build(wrongSigner));
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(null, CLAVE.toCharArray());
            keyStore.setKeyEntry(ALIAS, leafPair.getPrivate(), CLAVE.toCharArray(),
                    new Certificate[]{leaf, wrongIssuer});
            return encode(keyStore);
        } catch (Exception failure) {
            throw new IllegalStateException("No se pudo generar el PKCS#12 de prueba.", failure);
        }
    }

    public static byte[] certificateOnly(Instant reference) {
        try {
            KeyPair pair = keyPair("RSA");
            X509Certificate certificate = certificate(pair, "RSA",
                    reference.minus(1, ChronoUnit.DAYS), reference.plus(365, ChronoUnit.DAYS));
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(null, CLAVE.toCharArray());
            keyStore.setCertificateEntry("solo-certificado", certificate);
            return encode(keyStore);
        } catch (Exception failure) {
            throw new IllegalStateException("No se pudo generar el PKCS#12 de prueba.", failure);
        }
    }

    private static KeyPair keyPair(String algorithm) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance(algorithm);
        if ("RSA".equals(algorithm)) {
            generator.initialize(2048);
        } else {
            generator.initialize(256);
        }
        return generator.generateKeyPair();
    }

    private static X509Certificate certificate(KeyPair pair, String algorithm, Instant notBefore,
                                               Instant notAfter) throws Exception {
        X500Name name = new X500Name("CN=" + HOLDER
                + ", O=Universidad de las Fuerzas Armadas ESPE, C=EC");
        String signatureAlgorithm = "RSA".equals(algorithm) ? "SHA256withRSA" : "SHA256withECDSA";
        ContentSigner signer = new JcaContentSignerBuilder(signatureAlgorithm).build(pair.getPrivate());
        var builder = new JcaX509v3CertificateBuilder(name, BigInteger.valueOf(20260001L),
                Date.from(notBefore), Date.from(notAfter), name, pair.getPublic());
        return new JcaX509CertificateConverter().getCertificate(builder.build(signer));
    }

    private static byte[] encode(KeyStore keyStore) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        keyStore.store(output, CLAVE.toCharArray());
        return output.toByteArray();
    }
}
