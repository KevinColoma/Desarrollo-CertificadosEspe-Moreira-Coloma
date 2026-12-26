/**
 * Archivo: AdminNotificationService.java. Modulo: certificados.
 * Servicio de bandeja administrativa de notificaciones derivadas de firmas y pendientes.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.AdminNotificationDTO;
import ec.edu.espe.sigi.certificates.core.repository.admin.AdminNotificationRepository;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcDirectorDemoRepository;
import org.springframework.stereotype.Service;

@Service
public class AdminNotificationService {

    private final AdminNotificationRepository repository;
    private final JdbcDirectorDemoRepository directorRepository;

    public AdminNotificationService(AdminNotificationRepository repository,
                                    JdbcDirectorDemoRepository directorRepository) {
        this.repository = repository;
        this.directorRepository = directorRepository;
    }

    public AdminNotificationDTO.Overview overview() {
        return new AdminNotificationDTO.Overview(repository.countSigned(), repository.countUnreadNotices(),
                directorRepository.pendingCount(), repository.findNotices());
    }
}
