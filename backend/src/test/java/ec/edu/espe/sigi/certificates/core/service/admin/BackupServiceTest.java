/**
 * Archivo: BackupServiceTest.java. Modulo: certificados.
 * Pruebas unitarias de descarga de respaldos y proteccion frente a rutas fuera del directorio base.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.BackupDTO;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.admin.BackupRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BackupServiceTest {

    @Mock
    private BackupRepository repository;
    @Mock
    private AuditService audit;
    @Mock
    private DataSource dataSource;

    private Path baseDir;
    private Path outsideDir;
    private BackupService service;

    @BeforeEach
    void setUp() throws IOException {
        baseDir = Files.createTempDirectory("sigi-backups-base");
        outsideDir = Files.createTempDirectory("sigi-backups-outside");
        Clock clock = Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC);
        service = new BackupService(dataSource, repository, audit, clock, baseDir.toString());
    }

    @AfterEach
    void tearDown() throws IOException {
        deleteTree(baseDir);
        deleteTree(outsideDir);
    }

    private static void deleteTree(Path root) throws IOException {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // limpieza de temporales de prueba
                }
            });
        }
    }

    private BackupDTO backup(String status) {
        return new BackupDTO(1L, "respaldo.zip", 4L, LocalDateTime.now(), "admin", status, null);
    }

    @Test
    void downloadReturnsFileInsideBaseDirectory() throws IOException {
        Path file = baseDir.resolve("respaldo.zip");
        Files.writeString(file, "ZIP!", StandardCharsets.UTF_8);
        when(repository.findById(1L)).thenReturn(Optional.of(backup("GENERADO")));
        when(repository.findPath(1L)).thenReturn(Optional.of(file.toString()));

        var result = service.download(1L);

        assertEquals("respaldo.zip", result.fileName());
        assertArrayEquals("ZIP!".getBytes(StandardCharsets.UTF_8), result.content());
    }

    @Test
    void downloadRejectsPathOutsideBaseDirectory() throws IOException {
        Path outside = outsideDir.resolve("secreto.zip");
        Files.writeString(outside, "SECRET", StandardCharsets.UTF_8);
        when(repository.findById(1L)).thenReturn(Optional.of(backup("GENERADO")));
        when(repository.findPath(1L)).thenReturn(Optional.of(outside.toString()));

        assertThrows(ResourceNotFoundException.class, () -> service.download(1L));
    }

    @Test
    void downloadRejectsMissingOrDeletedBackup() {
        when(repository.findById(2L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.download(2L));

        when(repository.findById(3L)).thenReturn(Optional.of(backup("ELIMINADO")));
        assertThrows(ResourceNotFoundException.class, () -> service.download(3L));
    }
}
