/**
 * Archivo: AdminNotificationServiceTest.java. Modulo: certificados.
 * Verifica el resumen de notificaciones administrativas.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminNotificationDTO;
import ec.edu.espe.sigi.certificates.core.repository.admin.AdminNotificationRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcDirectorDemoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminNotificationServiceTest {

    @Mock
    private AdminNotificationRepository repository;
    @Mock
    private JdbcDirectorDemoRepository directorRepository;

    @Test
    void overviewCombinesRepositoryCountersAndPendingSignatures() {
        var notice = new AdminNotificationDTO.Notice(1L, 2L, "Ana", "Luis", "CERT-2026-1",
                LocalDateTime.of(2026, 12, 26, 12, 0), false);
        when(repository.countSigned()).thenReturn(3L);
        when(repository.countUnreadNotices()).thenReturn(2L);
        when(repository.findNotices()).thenReturn(List.of(notice));
        when(directorRepository.pendingCount()).thenReturn(4L);

        var service = new AdminNotificationService(repository, directorRepository);
        var overview = service.overview();

        assertEquals(3L, overview.totalSigned());
        assertEquals(2L, overview.unreadNotices());
        assertEquals(4L, overview.pendingSignatures());
        assertEquals(1, overview.notices().size());
    }
}
