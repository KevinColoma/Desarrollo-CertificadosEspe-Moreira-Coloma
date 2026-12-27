/**
 * Archivo: GroupedCertificateServiceTest.java. Modulo: certificados.
 * Pruebas de titularidad, emision, aviso y descarga de certificados agrupados.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.identity.PersonIdentityDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import ec.edu.espe.sigi.certificates.core.repository.certificates.GroupedCertificateRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.service.administration.SignerService;
import ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GroupedCertificateServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-01T15:00:00Z");
    private static final OffsetDateTime ISSUED_AT = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);

    private final GroupedCertificateRepository repository = mock(GroupedCertificateRepository.class);
    private final ParticipationQueryService portfolio = mock(ParticipationQueryService.class);
    private final PersonIdentityReader people = mock(PersonIdentityReader.class);
    private final SignerService signers = mock(SignerService.class);
    private final OwnResourceAccess access = mock(OwnResourceAccess.class);
    private final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
    private final CertificatePreviewRenderer renderer = mock(CertificatePreviewRenderer.class);
    private final CertificatePdfGenerator generator = mock(CertificatePdfGenerator.class);
    private final NotificationPort notifications = mock(NotificationPort.class);
    private GroupedCertificateService service;

    @BeforeEach
    void setUp() {
        service = new GroupedCertificateService(repository, portfolio, people, signers, access, manager,
                Clock.fixed(NOW, ZoneOffset.UTC), renderer, generator, () -> 50, notifications);
    }

    @Test
    void existingReturnsTheStoredCertificatePdfForItsOwner() {
        var stored = new GroupedCertificateRepository.Stored(4L, "CERT-GRUPAL-4", "<html/>", ISSUED_AT, 55L);
        when(access.requireOwnerId(
                ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS))
                .thenReturn(7101L);
        when(repository.findById(7101L, 4L)).thenReturn(Optional.of(stored));
        byte[] pdf = {1, 2, 3};
        when(generator.generateGroupedSnapshot("<html/>", ISSUED_AT.toInstant(), 55L)).thenReturn(pdf);

        var generated = service.existing(4L);

        assertEquals(4L, generated.id());
        assertSame(pdf, generated.pdf());
        verify(generator).generateGroupedSnapshot("<html/>", ISSUED_AT.toInstant(), 55L);
        verifyNoInteractions(notifications);
    }

    @Test
    void existingRejectsInvalidForeignOrUnknownCertificates() {
        assertThrows(ResourceNotFoundException.class, () -> service.existing(0L));
        verifyNoInteractions(repository);

        when(access.requireOwnerId(
                ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS))
                .thenReturn(7101L);
        when(repository.findById(7101L, 99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.existing(99L));

        when(access.requireOwnerId(
                ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS))
                .thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () -> service.existing(4L));
        verifyNoInteractions(generator);
    }

    @Test
    void generatePersistsNotifiesAndSignsWithTheStoredSnapshot() {
        when(access.requireOwnerId(
                ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.GENERATE_OWN_GROUPED_CERTIFICATE))
                .thenReturn(7101L);
        when(portfolio.detail(8101L)).thenReturn(mock(ParticipationDetailResponseDTO.class));
        when(people.findById(7101L)).thenReturn(Optional.of(
                new PersonIdentityDTO(7101L, "Carlos", "Andrade", List.of("DOCENTE"))));
        when(people.findDepartment(7101L)).thenReturn(Optional.of("UGI"));
        when(signers.currentActive()).thenReturn(Optional.empty());
        when(repository.find(7101L, "8101")).thenReturn(Optional.empty());
        when(repository.insert(eq(7101L), eq("8101"), any(OffsetDateTime.class), isNull())).thenReturn(9L);
        when(renderer.renderGrouped(any(GroupedCertificateDocument.class))).thenReturn("<html>grupal</html>");
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
        byte[] pdf = {7, 8};
        when(generator.generateGroupedSnapshot(eq("<html>grupal</html>"), any(Instant.class), isNull()))
                .thenReturn(pdf);

        var generated = service.generate(List.of(8101L));

        assertEquals(9L, generated.id());
        assertSame(pdf, generated.pdf());
        verify(repository).lockOwner(7101L);
        verify(repository).complete(9L, 7101L, "CERT-GRUPAL-9", "<html>grupal</html>", List.of(8101L));
        verify(notifications).groupedCertificateIssued(7101L, 9L, "CERT-GRUPAL-9", 1);
        verify(manager).commit(any(TransactionStatus.class));
    }

    @Test
    void generateReusesAPriorCertificateWithoutNotifyingAgain() {
        var stored = new GroupedCertificateRepository.Stored(9L, "CERT-GRUPAL-9", "<html>previo</html>",
                ISSUED_AT, 55L);
        when(access.requireOwnerId(
                ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.GENERATE_OWN_GROUPED_CERTIFICATE))
                .thenReturn(7101L);
        when(portfolio.detail(8101L)).thenReturn(mock(ParticipationDetailResponseDTO.class));
        when(people.findById(7101L)).thenReturn(Optional.of(
                new PersonIdentityDTO(7101L, "Carlos", "Andrade", List.of("DOCENTE"))));
        when(people.findDepartment(7101L)).thenReturn(Optional.empty());
        when(signers.currentActive()).thenReturn(Optional.empty());
        when(repository.find(7101L, "8101")).thenReturn(Optional.of(stored));
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(mock(TransactionStatus.class));
        byte[] pdf = {4, 5};
        when(generator.generateGroupedSnapshot("<html>previo</html>", ISSUED_AT.toInstant(), 55L)).thenReturn(pdf);

        var generated = service.generate(List.of(8101L));

        assertEquals(9L, generated.id());
        assertSame(pdf, generated.pdf());
        verify(repository, never()).insert(anyLong(), any(), any(), any());
        verify(notifications, never()).groupedCertificateIssued(anyLong(), anyLong(), any(), anyInt());
    }

    @Test
    void previewRejectsInvalidSelectionsBeforeQueryingParticipations() {
        when(access.requireOwnerId(
                ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.GENERATE_OWN_GROUPED_CERTIFICATE))
                .thenReturn(7101L);

        assertThrows(BusinessException.class, () -> service.preview(List.of()));
        assertThrows(BusinessException.class, () -> service.preview(List.of(1L, 1L)));
        assertThrows(BusinessException.class, () -> service.preview(List.of(0L)));
        verifyNoInteractions(portfolio);
    }
}
