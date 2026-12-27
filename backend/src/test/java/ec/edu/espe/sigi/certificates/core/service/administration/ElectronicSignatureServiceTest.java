/**
 * Archivo: ElectronicSignatureServiceTest.java. Modulo: certificados.
 * Pruebas de validacion, cifrado en reposo y carga del PKCS#12 del firmante.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.support.TestPkcs12;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectronicSignatureServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");
    private static final String MASTER_KEY = Base64.getEncoder().encodeToString(patternKey());

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ElectronicSignatureService service = new ElectronicSignatureService(MASTER_KEY, clock);

    private static byte[] patternKey() {
        byte[] key = new byte[32];
        for (int index = 0; index < key.length; index++) {
            key[index] = (byte) (index + 1);
        }
        return key;
    }

    private static char[] password() {
        return TestPkcs12.CLAVE.toCharArray();
    }

    @Test
    void storesAndLoadsRsaKeystoreWithMetadata() {
        byte[] p12 = TestPkcs12.valid(NOW);
        var stored = service.store(p12, password());

        assertFalse(Arrays.equals(p12, stored.encryptedArchive()));
        assertEquals(TestPkcs12.ALIAS, stored.info().alias());
        assertEquals(TestPkcs12.HOLDER, stored.info().holder());
        assertTrue(stored.info().issuer().contains(TestPkcs12.HOLDER));
        assertEquals(64, stored.info().fingerprint().length());
        assertEquals(LocalDate.of(2026, 5, 31), stored.info().validFrom());
        assertEquals(LocalDate.of(2027, 6, 1), stored.info().validTo());

        var identity = service.load(stored.encryptedArchive(), stored.encryptedPassword());
        assertEquals(TestPkcs12.ALIAS, identity.alias());
        assertEquals(TestPkcs12.HOLDER, identity.holder());
        assertEquals("RSA", identity.privateKey().getAlgorithm());
        assertEquals("SHA256withRSA", identity.signatureAlgorithm());
        assertEquals(1, identity.chain().size());
    }

    @Test
    void supportsEcKeystores() {
        byte[] p12 = TestPkcs12.selfSigned("EC", NOW.minus(1, ChronoUnit.DAYS),
                NOW.plus(30, ChronoUnit.DAYS));
        var stored = service.store(p12, password());
        var identity = service.load(stored.encryptedArchive(), stored.encryptedPassword());
        assertEquals("EC", identity.privateKey().getAlgorithm());
        assertEquals("SHA256withECDSA", identity.signatureAlgorithm());
    }

    @Test
    void rejectsInvalidUploadsAndCertificates() {
        byte[] valid = TestPkcs12.valid(NOW);
        assertThrows(BusinessException.class, () -> service.store(null, password()));
        assertThrows(BusinessException.class, () -> service.store(new byte[0], password()));
        assertThrows(BusinessException.class,
                () -> service.store(new byte[ElectronicSignatureService.MAX_P12_BYTES + 1], password()));
        assertThrows(BusinessException.class, () -> service.store(valid, new char[0]));
        assertThrows(BusinessException.class, () -> service.store(valid, new char[201]));
        assertThrows(BusinessException.class, () -> service.store(valid, "incorrecta".toCharArray()));
        assertThrows(BusinessException.class, () -> service.store(new byte[]{1, 2, 3}, password()));
        assertThrows(BusinessException.class,
                () -> service.store(TestPkcs12.certificateOnly(NOW), password()));

        byte[] expired = TestPkcs12.selfSigned("RSA", NOW.minus(10, ChronoUnit.DAYS),
                NOW.minus(1, ChronoUnit.DAYS));
        BusinessException expiredError = assertThrows(BusinessException.class,
                () -> service.store(expired, password()));
        assertTrue(expiredError.getMessage().contains("vencido"));

        byte[] future = TestPkcs12.selfSigned("RSA", NOW.plus(1, ChronoUnit.DAYS),
                NOW.plus(10, ChronoUnit.DAYS));
        BusinessException futureError = assertThrows(BusinessException.class,
                () -> service.store(future, password()));
        assertTrue(futureError.getMessage().contains("vigente"));
    }

    @Test
    void validatesKeyUsageAndCertificateChain() {
        assertThrows(BusinessException.class,
                () -> service.store(TestPkcs12.withKeyUsage(NOW, false), password()));
        BusinessException chainError = assertThrows(BusinessException.class,
                () -> service.store(TestPkcs12.withMismatchedChain(NOW), password()));
        assertTrue(chainError.getMessage().contains("cadena"));

        var allowed = service.store(TestPkcs12.withKeyUsage(NOW, true), password());
        assertEquals(TestPkcs12.HOLDER, allowed.info().holder());
    }

    @Test
    void rejectsExpiredCertificateOnLoad() {
        var stored = service.store(TestPkcs12.valid(NOW), password());
        Clock later = Clock.fixed(NOW.plus(400, ChronoUnit.DAYS), ZoneOffset.UTC);
        var laterService = new ElectronicSignatureService(MASTER_KEY, later);
        BusinessException error = assertThrows(BusinessException.class,
                () -> laterService.load(stored.encryptedArchive(), stored.encryptedPassword()));
        assertTrue(error.getMessage().contains("vencido"));
    }

    @Test
    void allowsSigningWithAKeystoreThatWasValidAtSigningTime() {
        var stored = service.store(TestPkcs12.valid(NOW), password());
        Clock later = Clock.fixed(NOW.plus(400, ChronoUnit.DAYS), ZoneOffset.UTC);
        var laterService = new ElectronicSignatureService(MASTER_KEY, later);
        assertThrows(BusinessException.class,
                () -> laterService.load(stored.encryptedArchive(), stored.encryptedPassword()));

        var identity = laterService.loadForSigning(stored.encryptedArchive(), stored.encryptedPassword(), NOW);
        assertEquals(TestPkcs12.HOLDER, identity.holder());

        BusinessException early = assertThrows(BusinessException.class,
                () -> laterService.loadForSigning(stored.encryptedArchive(), stored.encryptedPassword(),
                        NOW.minus(10, ChronoUnit.DAYS)));
        assertTrue(early.getMessage().contains("vigente"));
        assertEquals(TestPkcs12.HOLDER,
                service.loadForSigning(stored.encryptedArchive(), stored.encryptedPassword(), null).holder());
    }

    @Test
    void rejectsTamperedOrInvalidEncryptedMaterial() {
        var stored = service.store(TestPkcs12.valid(NOW), password());
        byte[] archive = stored.encryptedArchive().clone();
        archive[archive.length - 1] ^= 1;
        assertThrows(IllegalStateException.class,
                () -> service.load(archive, stored.encryptedPassword()));
        byte[] encryptedPassword = stored.encryptedPassword().clone();
        encryptedPassword[encryptedPassword.length - 1] ^= 1;
        assertThrows(IllegalStateException.class,
                () -> service.load(stored.encryptedArchive(), encryptedPassword));
        assertThrows(IllegalArgumentException.class, () -> service.load(null, null));
        assertThrows(IllegalStateException.class, () -> service.load(new byte[4], new byte[4]));
    }

    @Test
    void requiresAValidMasterKey() {
        var blank = new ElectronicSignatureService("", clock);
        assertFalse(blank.isConfigured());
        assertThrows(BusinessException.class,
                () -> blank.store(TestPkcs12.valid(NOW), password()));
        assertThrows(IllegalStateException.class, () -> blank.load(new byte[64], new byte[64]));

        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        assertFalse(new ElectronicSignatureService(shortKey, clock).isConfigured());
        assertFalse(new ElectronicSignatureService("no-es-base64!", clock).isConfigured());
        assertTrue(service.isConfigured());
    }
}
