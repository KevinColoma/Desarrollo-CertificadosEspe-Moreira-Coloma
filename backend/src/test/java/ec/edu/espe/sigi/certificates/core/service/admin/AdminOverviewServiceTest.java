/**
 * Archivo: AdminOverviewServiceTest.java. Modulo: certificados.
 * Prueba el resumen administrativo con firmante activo y datos tecnicos del sistema.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.OverviewDTO;
import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.repository.admin.AdminOverviewRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcDirectorDemoRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.TemplateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminOverviewServiceTest {

    @Mock
    private AdminOverviewRepository repository;
    @Mock
    private SignerRepository signers;
    @Mock
    private TemplateRepository templates;
    @Mock
    private JdbcDirectorDemoRepository directorRepository;

    @Test
    void overviewIncludesActiveSignerAndSystemInformation() {
        LocalDateTime serverTime = LocalDateTime.of(2026, 12, 26, 12, 0);
        when(templates.findActive()).thenReturn(Optional.empty());
        when(signers.findActive()).thenReturn(Optional.of(new SignerDTO.Active(1L, 7606L, "Patricia Cevallos",
                "Directora de Investigación", LocalDate.of(2026, 1, 1), "image/png", new byte[] {1})));
        when(repository.databaseProduct()).thenReturn("Oracle 21c");
        when(repository.serverTime()).thenReturn(serverTime);
        when(repository.counters(anyLong())).thenReturn(new OverviewDTO.Counters(
                1, 1, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 1, 0));
        when(directorRepository.pendingCount()).thenReturn(0L);

        var service = new AdminOverviewService(repository, signers, templates, directorRepository,
                "America/Guayaquil", "15m");
        var overview = service.overview();

        assertNotNull(overview);
        assertEquals("Patricia Cevallos", overview.system().signerName());
        assertEquals("Directora de Investigación", overview.system().signerPosition());
        assertEquals(LocalDate.of(2026, 1, 1), overview.system().signerStartDate());
        assertEquals("America/Guayaquil", overview.system().timeZone());
    }
}
