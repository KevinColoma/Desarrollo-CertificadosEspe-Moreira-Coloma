/**
 * Archivo: SignerServiceTest.java. Modulo: certificados.
 * Pruebas de alta, modificacion, baja y firma electronica del director firmante.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.certificates.SigningIdentity;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository.P12Data;
import ec.edu.espe.sigi.certificates.core.service.admin.AuditService;
import ec.edu.espe.sigi.certificates.core.service.certificates.PdfDigitalSignatureService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SignerServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-01T14:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private static final byte[] TINY_PNG = HexFormat.of().parseHex(
            "89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c489"
                    + "0000000d49444154789c6360000000020001e221bc330000000049454e44ae426082");
    private static final String PNG_DATA_URL = "data:image/png;base64,"
            + Base64.getEncoder().encodeToString(TINY_PNG);

    @Mock
    private SignerRepository repository;
    @Mock
    private AuditService audit;
    @Mock
    private ElectronicSignatureService electronicSignature;
    @Mock
    private PdfDigitalSignatureService pdfSigner;

    private SignerService service;

    @BeforeEach
    void setUp() {
        service = new SignerService(repository, audit, Clock.fixed(NOW, ZoneOffset.UTC),
                electronicSignature, pdfSigner);
    }

    private static SignerDTO.ElectronicSignature electronic() {
        return new SignerDTO.ElectronicSignature("firmante", "Directora Prueba", "BCE", "AB12",
                "F".repeat(64), LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1),
                LocalDateTime.of(2026, 6, 1, 9, 0));
    }

    private static SignerDTO.Summary signer(long id, String status, SignerDTO.ElectronicSignature electronic) {
        return new SignerDTO.Summary(id, 7602L, "Patricia Cevallos", "Directora de Investigación",
                LocalDate.of(2026, 1, 1), null, status, "image/png", TINY_PNG.length,
                LocalDateTime.of(2026, 1, 1, 9, 0), electronic);
    }

    private static ElectronicSignatureService.StoredP12 storedP12() {
        return new ElectronicSignatureService.StoredP12(new byte[]{1, 2, 3}, new byte[]{4, 5, 6},
                new ElectronicSignatureService.P12Info("firmante", "Directora Prueba", "BCE", "AB12",
                        "F".repeat(64), LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)));
    }

    private static SignerDTO.CreateRequest createRequest(Long personId, SignerDTO.NewPerson newPerson,
                                                         String position, LocalDate startDate,
                                                         String contentType, String imageBase64,
                                                         SignerDTO.P12Upload p12) {
        return new SignerDTO.CreateRequest(personId, newPerson, position, startDate, contentType,
                imageBase64, p12);
    }

    @Test
    void createsSignerWithExistingPersonImageAndElectronicSignature() {
        when(repository.personExists(7602L)).thenReturn(true);
        when(repository.activeStartDateForUpdate()).thenReturn(Optional.empty());
        when(repository.insert(7602L, "Directora de Investigación", LocalDate.of(2026, 1, 1),
                "image/png", TINY_PNG)).thenReturn(42L);
        when(electronicSignature.store(any(byte[].class), any(char[].class))).thenReturn(storedP12());
        when(repository.updateP12(eq(42L), any(P12Data.class))).thenReturn(1);
        when(repository.findById(42L)).thenReturn(Optional.of(signer(42L, "ACTIVO", electronic())));

        var result = service.create(createRequest(7602L, null, " Directora de Investigación ",
                LocalDate.of(2026, 1, 1), "image/png", PNG_DATA_URL,
                new SignerDTO.P12Upload("data:application/x-pkcs12;base64,AAA", "ClaveP12*2026")),
                "admin", "127.0.0.1");

        assertEquals(42L, result.id());
        verify(repository).insert(7602L, "Directora de Investigación", LocalDate.of(2026, 1, 1),
                "image/png", TINY_PNG);
        ArgumentCaptor<P12Data> captor = ArgumentCaptor.forClass(P12Data.class);
        verify(repository).updateP12(eq(42L), captor.capture());
        assertEquals("firmante", captor.getValue().alias());
        assertEquals("Directora Prueba", captor.getValue().holder());
        assertEquals(LocalDateTime.of(2026, 6, 1, 9, 0), captor.getValue().registeredAt());
        verify(audit).writeEvent("admin", null, "FIRMANTE_REGISTRADO", "DIRECTOR_FIRMANTE", "42",
                "Firmante registrado para persona 7602", "127.0.0.1");
        verify(audit).writeEvent(eq("admin"), isNull(), eq("FIRMA_ELECTRONICA_REGISTRADA"),
                eq("DIRECTOR_FIRMANTE"), eq("42"), contains("Directora Prueba"), eq("127.0.0.1"));
    }

    @Test
    void createsNewPersonAndClosesPreviousActiveSigner() {
        when(repository.identificationExists("1712345678", 0)).thenReturn(false);
        when(repository.teacherIdExists("T-1", 0)).thenReturn(false);
        when(repository.insertPerson(any(SignerDTO.NewPerson.class))).thenReturn(9001L);
        when(repository.activeStartDateForUpdate()).thenReturn(Optional.of(LocalDate.of(2025, 1, 1)));
        when(repository.findActive()).thenReturn(Optional.of(new SignerDTO.Active(1L, 7602L,
                "Patricia Cevallos", "Directora", LocalDate.of(2025, 1, 1), "image/png", TINY_PNG)));
        when(repository.insert(9001L, "Directora", TODAY, "image/png", TINY_PNG)).thenReturn(43L);
        when(repository.findById(43L)).thenReturn(Optional.of(signer(43L, "ACTIVO", null)));

        var result = service.create(createRequest(null,
                new SignerDTO.NewPerson(" 1712345678 ", " T-1 ", " Ana ", " Pérez ",
                        " ana@espe.edu.ec ", " UGI "),
                "Directora", TODAY, null, PNG_DATA_URL, null), "admin", "ip");

        assertEquals(43L, result.id());
        verify(repository).insertPerson(new SignerDTO.NewPerson("1712345678", "T-1", "Ana", "Pérez",
                "ana@espe.edu.ec", "UGI"));
        verify(repository).closeActive(1L, TODAY);
        verify(repository, never()).updateP12(anyLong(), any());
        verify(audit).writeEvent("admin", 9001L, "PERSONA_CREADA", "PERSONA", "9001",
                "Persona creada para firmante: Ana Pérez", "ip");
    }

    @Test
    void validatesCreatePreconditionsAndPersonSelection() {
        assertThrows(BusinessException.class, () -> service.create(null, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", null, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "x", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY.plusDays(1), "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L,
                new SignerDTO.NewPerson("1712345678", null, "Ana", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null, null,
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));

        when(repository.personExists(9999L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.create(createRequest(9999L, null,
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
    }

    @Test
    void validatesCreateImageAndP12() {
        when(repository.personExists(7602L)).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/png", null, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/png", "%%%", null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/png",
                Base64.getEncoder().encodeToString("hola".getBytes()), null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/jpeg", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/png",
                Base64.getEncoder().encodeToString(new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4, 5}),
                null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/png", PNG_DATA_URL,
                new SignerDTO.P12Upload("no-es-base64!", "clave")), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/png", PNG_DATA_URL,
                new SignerDTO.P12Upload("AAA", "")), "admin", "ip"));
        when(electronicSignature.store(any(byte[].class), any(char[].class)))
                .thenThrow(new BusinessException("Contraseña incorrecta"));
        BusinessException failure = assertThrows(BusinessException.class, () -> service.create(
                createRequest(7602L, null, "Directora", TODAY, "image/png", PNG_DATA_URL,
                        new SignerDTO.P12Upload("AAA", "mala")), "admin", "ip"));
        assertEquals("Contraseña incorrecta", failure.getMessage());
    }

    @Test
    void rejectsActiveStartDateNotAfterCurrentSigner() {
        when(repository.personExists(7602L)).thenReturn(true);
        when(repository.activeStartDateForUpdate()).thenReturn(Optional.of(TODAY));
        assertThrows(BusinessException.class, () -> service.create(createRequest(7602L, null,
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
    }

    @Test
    void validatesNewPersonFieldsAndDuplicates() {
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("ab", null, "Ana", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345678", null, "A", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345678", null, "Ana", " ", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345678", null, "Ana", "Pérez", "mal", null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345678", null, "Ana", "Pérez", null, "x".repeat(151)),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345678", "x", "Ana", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345678", "T".repeat(51), "Ana", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));

        when(repository.identificationExists("1712345678", 0)).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345678", null, "Ana", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));

        when(repository.identificationExists("1712345679", 0)).thenReturn(false);
        when(repository.teacherIdExists("T-9", 0)).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345679", "T-9", "Ana", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));

        when(repository.identificationExists("1712345680", 0)).thenReturn(false);
        when(repository.teacherIdExists("T-10", 0)).thenReturn(false);
        when(repository.insertPerson(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertThrows(BusinessException.class, () -> service.create(createRequest(null,
                new SignerDTO.NewPerson("1712345680", "T-10", "Ana", "Pérez", null, null),
                "Directora", TODAY, "image/png", PNG_DATA_URL, null), "admin", "ip"));
    }

    @Test
    void updatesActiveSignerPersonCargoImageAndP12() {
        var active = signer(7L, "ACTIVO", electronic());
        when(repository.findById(7L)).thenReturn(Optional.of(active));
        when(repository.latestEndDateExcluding(7L)).thenReturn(LocalDate.of(2025, 12, 31));
        when(repository.personExists(7505L)).thenReturn(true);
        when(repository.updateSigner(7L, 7505L, "Directora de Investigación", TODAY)).thenReturn(1);
        when(repository.updateImage(7L, "image/png", TINY_PNG)).thenReturn(1);
        when(electronicSignature.store(any(byte[].class), any(char[].class))).thenReturn(storedP12());
        when(repository.updateP12(eq(7L), any(P12Data.class))).thenReturn(1);

        var result = service.update(7L, new SignerDTO.UpdateRequest(7505L, null,
                "Directora de Investigación", TODAY, "image/png", PNG_DATA_URL,
                new SignerDTO.P12Upload("AAA", "ClaveP12*2026"), false), "admin", "ip");

        assertEquals(7L, result.id());
        verify(repository).updateSigner(7L, 7505L, "Directora de Investigación", TODAY);
        verify(repository).updateImage(7L, "image/png", TINY_PNG);
        verify(repository).updateP12(eq(7L), any(P12Data.class));
        verify(audit).writeEvent(eq("admin"), isNull(), eq("FIRMA_ELECTRONICA_REGISTRADA"),
                eq("DIRECTOR_FIRMANTE"), eq("7"), contains("Directora Prueba"), eq("ip"));
        verify(audit).writeEvent("admin", null, "FIRMANTE_ACTUALIZADO", "DIRECTOR_FIRMANTE", "7",
                "Firmante actualizado para persona 7505", "ip");
    }

    @Test
    void updateKeepsCurrentValuesAndRemovesElectronicSignature() {
        var active = signer(7L, "ACTIVO", electronic());
        when(repository.findById(7L)).thenReturn(Optional.of(active));
        when(repository.latestEndDateExcluding(7L)).thenReturn(LocalDate.of(2025, 12, 31));
        when(repository.clearP12(7L)).thenReturn(1);

        service.update(7L, new SignerDTO.UpdateRequest(null, null, null, null, null, null, null, true),
                "admin", "ip");

        verify(repository, never()).updateSigner(anyLong(), anyLong(), any(), any());
        verify(repository, never()).updateImage(anyLong(), any(), any());
        verify(repository).clearP12(7L);
        verify(audit).writeEvent("admin", null, "FIRMA_ELECTRONICA_ELIMINADA", "DIRECTOR_FIRMANTE", "7",
                "Firma electrónica eliminada del firmante", "ip");
    }

    @Test
    void updateWithoutElectronicSignatureDoesNotClearAnything() {
        when(repository.findById(7L)).thenReturn(Optional.of(signer(7L, "ACTIVO", null)));
        when(repository.latestEndDateExcluding(7L)).thenReturn(LocalDate.of(2025, 12, 31));

        service.update(7L, new SignerDTO.UpdateRequest(null, null, null, null, null, null, null, true),
                "admin", "ip");

        verify(repository, never()).clearP12(anyLong());
    }

    @Test
    void updateCreatesNewPersonWhenRequested() {
        when(repository.findById(7L)).thenReturn(Optional.of(signer(7L, "ACTIVO", null)));
        when(repository.latestEndDateExcluding(7L)).thenReturn(LocalDate.of(2025, 12, 31));
        when(repository.identificationExists("1799999999", 0)).thenReturn(false);
        when(repository.insertPerson(any())).thenReturn(9100L);
        when(repository.updateSigner(7L, 9100L, "Directora", TODAY)).thenReturn(1);

        service.update(7L, new SignerDTO.UpdateRequest(null,
                new SignerDTO.NewPerson("1799999999", null, "Nueva", "Firmante", null, null),
                "Directora", TODAY, null, null, null, false), "admin", "ip");

        verify(repository).insertPerson(new SignerDTO.NewPerson("1799999999", null, "Nueva", "Firmante",
                null, null));
        verify(repository).updateSigner(7L, 9100L, "Directora", TODAY);
    }

    @Test
    void validatesUpdateRules() {
        assertThrows(ResourceNotFoundException.class, () -> service.update(99L,
                new SignerDTO.UpdateRequest(null, null, null, null, null, null, null, false), "admin", "ip"));

        when(repository.findById(8L)).thenReturn(Optional.of(signer(8L, "INACTIVO", null)));
        BusinessException inactive = assertThrows(BusinessException.class, () -> service.update(8L,
                new SignerDTO.UpdateRequest(null, null, null, null, null, null, null, false), "admin", "ip"));
        assertEquals("Solo se puede modificar el firmante vigente.", inactive.getMessage());

        when(repository.findById(7L)).thenReturn(Optional.of(signer(7L, "ACTIVO", electronic())));
        assertThrows(BusinessException.class, () -> service.update(7L, null, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7602L, null, "x", null, null, null, null, false), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7602L, null, null, TODAY.plusDays(1), null, null, null, false), "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7505L, new SignerDTO.NewPerson("1799999999", null, "Nueva", "Firmante", null, null),
                null, null, null, null, null, false), "admin", "ip"));

        when(repository.latestEndDateExcluding(7L)).thenReturn(LocalDate.of(2026, 1, 1));
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7602L, null, null, LocalDate.of(2025, 12, 31), null, null, null, false), "admin", "ip"));

        when(repository.latestEndDateExcluding(7L)).thenReturn(LocalDate.of(2025, 12, 31));
        when(repository.personExists(9999L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                9999L, null, null, null, null, null, null, false), "admin", "ip"));

        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7602L, null, null, null, null, null, new SignerDTO.P12Upload("AAA", "clave"), true),
                "admin", "ip"));
    }

    @Test
    void updateFailsWhenRepositoryDoesNotApplyChanges() {
        when(repository.findById(7L)).thenReturn(Optional.of(signer(7L, "ACTIVO", electronic())));
        when(repository.latestEndDateExcluding(7L)).thenReturn(LocalDate.of(2025, 12, 31));
        when(repository.personExists(7505L)).thenReturn(true);
        when(repository.updateSigner(7L, 7505L, "Directora de Investigación", TODAY)).thenReturn(0);
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7505L, null, "Directora de Investigación", TODAY, null, null, null, false), "admin", "ip"));

        when(repository.updateSigner(7L, 7602L, "Directora de Investigación", TODAY)).thenReturn(1);
        when(repository.updateImage(7L, "image/png", TINY_PNG)).thenReturn(0);
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7602L, null, "Directora de Investigación", TODAY, "image/png", PNG_DATA_URL,
                null, false), "admin", "ip"));

        when(electronicSignature.store(any(byte[].class), any(char[].class))).thenReturn(storedP12());
        when(repository.updateP12(eq(7L), any(P12Data.class))).thenReturn(0);
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7602L, null, "Directora de Investigación", TODAY, null, null,
                new SignerDTO.P12Upload("AAA", "clave"), false), "admin", "ip"));

        when(repository.clearP12(7L)).thenReturn(0);
        assertThrows(BusinessException.class, () -> service.update(7L, new SignerDTO.UpdateRequest(
                7602L, null, "Directora de Investigación", TODAY, null, null, null, true), "admin", "ip"));
    }

    @Test
    void deactivatesActiveSignerAndValidatesState() {
        when(repository.findById(1L)).thenReturn(Optional.of(signer(1L, "ACTIVO", null)));
        when(repository.closeActive(1L, TODAY)).thenReturn(1);
        service.deactivate(1L, "admin", "ip");
        verify(audit).writeEvent("admin", null, "FIRMANTE_DESACTIVADO", "DIRECTOR_FIRMANTE", "1",
                "Vigencia finalizada el 2026-06-01", "ip");

        var startingToday = new SignerDTO.Summary(2L, 7602L, "Patricia", "Directora", TODAY, null,
                "ACTIVO", "image/png", 10L, LocalDateTime.of(2026, 6, 1, 9, 0), null);
        when(repository.findById(2L)).thenReturn(Optional.of(startingToday));
        when(repository.closeActive(2L, TODAY.plusDays(1))).thenReturn(1);
        service.deactivate(2L, "admin", "ip");
        verify(repository).closeActive(2L, TODAY.plusDays(1));

        when(repository.findById(3L)).thenReturn(Optional.of(signer(3L, "INACTIVO", null)));
        BusinessException inactive = assertThrows(BusinessException.class,
                () -> service.deactivate(3L, "admin", "ip"));
        assertEquals("El firmante ya está inactivo.", inactive.getMessage());

        when(repository.findById(4L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.deactivate(4L, "admin", "ip"));

        when(repository.findById(5L)).thenReturn(Optional.of(signer(5L, "ACTIVO", null)));
        when(repository.closeActive(5L, TODAY)).thenReturn(0);
        assertThrows(BusinessException.class, () -> service.deactivate(5L, "admin", "ip"));
    }

    @Test
    void signsPdfOnlyWithTheSignerConfiguredOnTheDocument() {
        byte[] pdf = {1, 2, 3};
        assertSame(pdf, service.signPdf(pdf, NOW, null));
        assertSame(pdf, service.signPdf(pdf, null, 55L));
        verifyNoInteractions(electronicSignature, pdfSigner);

        when(repository.findEncryptedP12BySignerId(55L)).thenReturn(Optional.empty());
        assertSame(pdf, service.signPdf(pdf, NOW, 55L));
        verifyNoInteractions(electronicSignature, pdfSigner);

        when(repository.findEncryptedP12BySignerId(55L)).thenReturn(Optional.of(
                new SignerRepository.EncryptedP12(new byte[]{1}, new byte[]{2})));
        SigningIdentity identity = mock(SigningIdentity.class);
        when(electronicSignature.loadForSigning(new byte[]{1}, new byte[]{2}, NOW)).thenReturn(identity);
        byte[] signed = {9, 9, 9};
        when(pdfSigner.sign(pdf, identity, NOW)).thenReturn(signed);
        assertSame(signed, service.signPdf(pdf, NOW, 55L));

        assertThrows(PdfGenerationException.class, () -> service.signPdf(null, NOW, 55L));
        when(pdfSigner.sign(pdf, identity, NOW)).thenThrow(new PdfGenerationException());
        assertThrows(PdfGenerationException.class, () -> service.signPdf(pdf, NOW, 55L));
        when(electronicSignature.loadForSigning(new byte[]{1}, new byte[]{2}, NOW))
                .thenThrow(new IllegalStateException("dañado"));
        assertThrows(PdfGenerationException.class, () -> service.signPdf(pdf, NOW, 55L));
    }

    @Test
    void delegatesQueriesToRepository() {
        var active = new SignerDTO.Active(1L, 7602L, "Patricia", "Directora", LocalDate.of(2026, 1, 1),
                "image/png", TINY_PNG);
        var summary = signer(1L, "ACTIVO", null);
        when(repository.findActive()).thenReturn(Optional.of(active));
        when(repository.findAll()).thenReturn(List.of(summary));
        when(repository.searchPersons("pat")).thenReturn(List.of(
                new SignerDTO.PersonOption(7602L, "ID", "Patricia Cevallos")));

        assertEquals(active, service.currentActive().orElseThrow());
        assertSame(TINY_PNG, service.activeImage());
        assertEquals(List.of(summary), service.list());
        assertEquals(1, service.searchPersons("pat").size());

        when(repository.findActive()).thenReturn(Optional.empty());
        assertNull(service.activeImage());
    }
}
