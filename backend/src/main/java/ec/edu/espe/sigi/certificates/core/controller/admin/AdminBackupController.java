/**
 * Archivo: AdminBackupController.java. Modulo: certificados.
 * Endpoints del panel para generar, listar y descargar respaldos logicos.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.BackupDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.BackupService;
import ec.edu.espe.sigi.certificates.security.LocalAccessControl;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1.0/private/admin/backups")
public class AdminBackupController {

    private final BackupService service;

    public AdminBackupController(BackupService service) {
        this.service = service;
    }

    @GetMapping
    public List<BackupDTO> list() {
        return service.list();
    }

    @PostMapping
    public ResponseEntity<BackupDTO> generate(HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.generate(actor, http.getRemoteAddr()));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable long id) {
        var file = service.download(id);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName() + "\"")
                .body(file.content());
    }
}
