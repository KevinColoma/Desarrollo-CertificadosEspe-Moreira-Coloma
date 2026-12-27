/**
 * Archivo: ReceptionServiceTest.java. Modulo: certificados.
 * Pruebas de busqueda de solicitantes por criterios y validacion de consultas.
 */
package ec.edu.espe.sigi.certificates.core.service.reception;

import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.Applicant;
import ec.edu.espe.sigi.certificates.core.dto.reception.ReceptionDTO.ApplicantCandidate;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.reception.ReceptionRepository;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceptionServiceTest {

    @Mock
    private ReceptionRepository repository;
    @Mock
    private Validator validator;

    private ReceptionService service(AtomicBoolean actorChecked) {
        return new ReceptionService(repository, () -> {
            actorChecked.set(true);
            return 7601L;
        }, mock(PlatformTransactionManager.class),
                Clock.fixed(Instant.parse("2026-06-01T15:00:00Z"), ZoneOffset.UTC), validator);
    }

    @Test
    void searchesApplicantsWithTrimmmedCriterionAfterPermissionCheck() {
        AtomicBoolean checked = new AtomicBoolean(false);
        var repository2 = repository;
        var candidate = new ApplicantCandidate(7701L, "1712345678", "T-1", "Exdocente Demo",
                "demo@espe.edu.ec", "UGI", 3L);
        when(repository2.searchApplicants("Exdocente")).thenReturn(List.of(candidate));

        List<ApplicantCandidate> result = service(checked).searchApplicants("  Exdocente  ");

        assertTrue(checked.get());
        assertEquals(List.of(candidate), result);
    }

    @Test
    void rejectsBlankOrOversizedApplicantSearch() {
        AtomicBoolean checked = new AtomicBoolean(false);
        assertThrows(BusinessException.class, () -> service(checked).searchApplicants(" "));
        assertThrows(BusinessException.class, () -> service(checked).searchApplicants(null));
        assertThrows(BusinessException.class, () -> service(checked).searchApplicants("x".repeat(101)));
        verify(repository, never()).searchApplicants(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void applicantStillResolvesExactIdentificationAndReportsMissing() {
        var service = service(new AtomicBoolean(false));
        var applicant = new Applicant(7701L, "1712345678", "Exdocente Demo", List.of());
        when(repository.applicant("1712345678")).thenReturn(applicant);
        assertEquals(applicant, service.applicant(" 1712345678 "));
        when(repository.applicant("999")).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.applicant("999"));
        assertThrows(BusinessException.class, () -> service.applicant(" "));
    }
}
