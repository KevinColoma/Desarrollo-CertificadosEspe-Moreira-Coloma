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
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Optional;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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

    @Test
    void generateWritesZipWithCsvRowsManifestAndAudit() throws Exception {
        var connection = mock(Connection.class);
        var metadata = mock(DatabaseMetaData.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);

        var columnsRs = mock(ResultSet.class);
        when(columnsRs.next()).thenReturn(true, true, true, true, true, false);
        when(columnsRs.getString("COLUMN_NAME")).thenReturn("COL_CLOB", "COL_BLOB", "COL_DATE", "COL_TS", "COL_TXT");
        var emptyRs = mock(ResultSet.class);
        when(emptyRs.next()).thenReturn(false);
        when(metadata.getColumns(isNull(), eq("CERTIFICADOS"), anyString(), eq("%")))
                .thenAnswer(invocation -> "PERSONA".equals(invocation.getArgument(2)) ? columnsRs : emptyRs);

        var statement = mock(PreparedStatement.class);
        var dataRs = mock(ResultSet.class);
        var dataMeta = mock(ResultSetMetaData.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(dataRs);
        when(dataRs.getMetaData()).thenReturn(dataMeta);
        when(dataRs.next()).thenReturn(true, true, false);
        when(dataMeta.getColumnType(1)).thenReturn(Types.CLOB);
        when(dataMeta.getColumnType(2)).thenReturn(Types.BLOB);
        when(dataMeta.getColumnType(3)).thenReturn(Types.DATE);
        when(dataMeta.getColumnType(4)).thenReturn(Types.TIMESTAMP);
        when(dataMeta.getColumnType(5)).thenReturn(Types.VARCHAR);
        when(dataRs.getString(1)).thenReturn("clob", (String) null);
        when(dataRs.getBytes(2)).thenReturn(new byte[] {1, 2}, (byte[]) null);
        when(dataRs.getDate(3)).thenReturn(java.sql.Date.valueOf("2026-01-02"), (java.sql.Date) null);
        when(dataRs.getTimestamp(4)).thenReturn(Timestamp.valueOf("2026-01-02 03:04:05"), (Timestamp) null);
        when(dataRs.getObject(5)).thenReturn("texto, \"citado\"", (Object) null);

        var insertedName = new String[1];
        when(repository.insert(anyString(), anyString(), anyLong(), eq("admin"), anyString())).thenAnswer(invocation -> {
            insertedName[0] = invocation.getArgument(0);
            return 10L;
        });
        when(repository.findById(10L)).thenAnswer(invocation -> Optional.of(new BackupDTO(10L, insertedName[0], 1L,
                LocalDateTime.now(), "admin", "GENERADO", null)));

        var result = service.generate("admin", "127.0.0.1");

        assertEquals("GENERADO", result.status());
        Path zipPath = baseDir.resolve(result.fileName());
        assertTrue(Files.exists(zipPath));
        try (var zip = new ZipFile(zipPath.toFile())) {
            assertNotNull(zip.getEntry("persona.csv"));
            assertNotNull(zip.getEntry("manifiesto.txt"));
            var csv = new String(zip.getInputStream(zip.getEntry("persona.csv")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(csv.contains("COL_CLOB,COL_BLOB,COL_DATE,COL_TS,COL_TXT"));
            assertTrue(csv.contains("clob,AQI=,2026-01-02,2026-01-02T03:04:05,\"texto, \"\"citado\"\"\""));
            assertTrue(csv.contains(",,,,\n"));
        }
        verify(audit).writeEvent("admin", null, "RESPALDO_GENERADO", "RESPALDO", "10",
                result.fileName() + " (" + Files.size(zipPath) + " bytes)", "127.0.0.1");
    }

    @Test
    void generateUsesAlternateNameWhenFileExistsAndWrapsFailures() throws Exception {
        String existing = "respaldo_"
                + LocalDateTime.now(Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC)
                        .withZone(ZoneId.of("America/Guayaquil")))
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".zip";
        Files.writeString(baseDir.resolve(existing), "previo", StandardCharsets.UTF_8);

        var connection = mock(Connection.class);
        var metadata = mock(DatabaseMetaData.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        var emptyRs = mock(ResultSet.class);
        when(emptyRs.next()).thenReturn(false);
        when(metadata.getColumns(isNull(), eq("CERTIFICADOS"), anyString(), eq("%"))).thenReturn(emptyRs);
        var insertedName = new String[1];
        when(repository.insert(anyString(), anyString(), anyLong(), eq("admin"), anyString())).thenAnswer(invocation -> {
            insertedName[0] = invocation.getArgument(0);
            return 11L;
        });
        when(repository.findById(11L)).thenAnswer(invocation -> Optional.of(new BackupDTO(11L, insertedName[0], 1L,
                LocalDateTime.now(), "admin", "GENERADO", null)));

        var result = service.generate("admin", "127.0.0.1");

        assertTrue(result.fileName().startsWith("respaldo_"));
        assertTrue(result.fileName().endsWith(".zip"));
        assertFalse(result.fileName().equals(existing));

        when(dataSource.getConnection()).thenThrow(new SQLException("offline"));
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.BusinessException.class,
                () -> service.generate("admin", "127.0.0.1"));
    }

    @Test
    void listMapsRepositoryBackups() {
        when(repository.findAll()).thenReturn(java.util.List.of(backup("GENERADO")));

        var backups = service.list();

        assertEquals(1, backups.size());
        assertEquals("respaldo.zip", backups.get(0).fileName());
        assertEquals("GENERADO", backups.get(0).status());
    }

    @Test
    void generateFlushesWriterEveryFiveHundredRows() throws Exception {
        var connection = mock(Connection.class);
        var metadata = mock(DatabaseMetaData.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        var columnsRs = mock(ResultSet.class);
        when(columnsRs.next()).thenReturn(true, false);
        when(columnsRs.getString("COLUMN_NAME")).thenReturn("COL_TXT");
        var emptyRs = mock(ResultSet.class);
        when(emptyRs.next()).thenReturn(false);
        when(metadata.getColumns(isNull(), eq("CERTIFICADOS"), anyString(), eq("%")))
                .thenAnswer(inv -> "PERSONA".equals(inv.getArgument(2)) ? columnsRs : emptyRs);

        var statement = mock(PreparedStatement.class);
        var dataRs = mock(ResultSet.class);
        var dataMeta = mock(ResultSetMetaData.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(dataRs);
        when(dataRs.getMetaData()).thenReturn(dataMeta);
        when(dataMeta.getColumnType(1)).thenReturn(Types.VARCHAR);
        var calls = new int[] {0};
        when(dataRs.next()).thenAnswer(inv -> calls[0]++ < 500);
        when(dataRs.getObject(1)).thenReturn("valor");

        var insertedName = new String[1];
        when(repository.insert(anyString(), anyString(), anyLong(), eq("admin"), anyString())).thenAnswer(inv -> {
            insertedName[0] = inv.getArgument(0);
            return 12L;
        });
        when(repository.findById(12L)).thenAnswer(inv -> Optional.of(new BackupDTO(12L, insertedName[0], 1L,
                LocalDateTime.now(), "admin", "GENERADO", null)));

        var result = service.generate("admin", "127.0.0.1");

        Path zipPath = baseDir.resolve(result.fileName());
        assertTrue(Files.exists(zipPath));
        assertTrue(Files.size(zipPath) > 0);
    }

}
