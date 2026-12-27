/**
 * Archivo: BackupService.java. Modulo: certificados.
 * Genera respaldos logicos ZIP con CSV de las tablas propias y registra su trazabilidad.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.BackupDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.admin.BackupRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final List<String> TABLES = List.of(
            "PERSONA", "ROL", "PERMISO", "ROL_PERMISO", "PERSONA_ROL", "USUARIO",
            "PROYECTO_INVESTIGACION", "PROYECTO_DEPARTAMENTO", "ACTIVIDAD_CERTIFICABLE", "ACTIVIDAD_PROYECTO",
            "LIBRO", "PUBLICACION", "GRUPO_INVESTIGACION", "RED_INVESTIGACION", "PARTICIPACION",
            "PARTICIPACION_FUNCION", "CASO_ADMINISTRATIVO", "SOLICITUD_CERTIFICADO", "REVISION_ADMINISTRATIVA",
            "DIRECTOR_FIRMANTE", "CERTIFICADO", "CONFIRMACION_FIRMA", "ACLARACION_SOLICITUD", "RECEPCION_CASO",
            "NOTIFICACION_LECTURA", "CERTIFICADO_GRUPAL", "CERTIFICADO_GRUPAL_ITEM", "PLANTILLA_CERTIFICADO",
            "PARAMETRO_SISTEMA", "CATALOGO", "CATALOGO_ITEM", "AUDITORIA");

    private final DataSource dataSource;
    private final BackupRepository repository;
    private final AuditService audit;
    private final Clock clock;
    private final Path baseDirectory;

    public BackupService(DataSource dataSource, BackupRepository repository, AuditService audit, Clock clock,
                         @Value("${app.backup.directory:./backups}") String backupDirectory) {
        this.dataSource = dataSource;
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
        this.baseDirectory = Paths.get(backupDirectory).toAbsolutePath().normalize();
    }

    public List<BackupDTO> list() {
        return repository.findAll().stream()
                .map(backup -> new BackupDTO(backup.id(), backup.fileName(), backup.sizeBytes(),
                        backup.generatedAt(), backup.username(), backup.status(), backup.observation()))
                .toList();
    }

    public BackupDTO generate(String actor, String ip) {
        LocalDateTime now = LocalDateTime.now(clock.withZone(ZONE));
        try {
            Files.createDirectories(baseDirectory);
            String fileName = "respaldo_" + STAMP.format(now) + ".zip";
            Path target = baseDirectory.resolve(fileName).normalize();
            if (!target.startsWith(baseDirectory)) {
                throw new IllegalStateException("Ruta de respaldo no permitida.");
            }
            if (Files.exists(target)) {
                fileName = "respaldo_" + STAMP.format(now) + "_" + System.nanoTime() % 1000 + ".zip";
                target = baseDirectory.resolve(fileName).normalize();
            }
            writeBackup(target, now);
            long size = Files.size(target);
            long id = repository.insert(fileName, target.toString(), size, actor,
                    "Respaldo lógico de tablas del módulo");
            audit.writeEvent(actor, null, "RESPALDO_GENERADO", "RESPALDO", Long.toString(id),
                    fileName + " (" + size + " bytes)", ip);
            return repository.findById(id).orElseThrow();
        } catch (IOException | SQLException failure) {
            log.error("Backup generation failed", failure);
            throw new BusinessException("No se pudo generar el respaldo lógico. Revisa el directorio configurado.");
        }
    }

    @SuppressWarnings("java:S6218") // DTO de descarga: no se compara por contenido.
    public record BackupFile(String fileName, byte[] content) {
    }

    public BackupFile download(long id) {
        var backup = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Respaldo no encontrado."));
        if (!"GENERADO".equals(backup.status())) {
            throw new ResourceNotFoundException("El archivo del respaldo no está disponible.");
        }
        String path = repository.findPath(id).orElseThrow(() -> new ResourceNotFoundException("Respaldo no encontrado."));
        Path file = Paths.get(path).toAbsolutePath().normalize();
        if (!file.startsWith(baseDirectory) || !Files.isRegularFile(file)) {
            throw new ResourceNotFoundException("El archivo del respaldo no está disponible.");
        }
        try {
            return new BackupFile(backup.fileName(), Files.readAllBytes(file));
        } catch (IOException failure) {
            throw new ResourceNotFoundException("El archivo del respaldo no está disponible.");
        }
    }

    private void writeBackup(Path target, LocalDateTime now) throws IOException, SQLException {
        try (var connection = dataSource.getConnection();
             var zip = new ZipOutputStream(Files.newOutputStream(target))) {
            for (String table : TABLES) {
                List<String> columns = columns(connection, table);
                if ("USUARIO".equals(table)) {
                    // El respaldo logico no exporta hashes de contraseña.
                    columns.remove("CLAVE_HASH");
                }
                if (columns.isEmpty()) {
                    continue;
                }
                zip.putNextEntry(new ZipEntry(table.toLowerCase(Locale.ROOT) + ".csv"));
                var writer = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
                writeCsv(connection, writer, table, columns);
                writer.flush();
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry("manifiesto.txt"));
            var manifest = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
            manifest.write("Respaldo lógico del módulo certificados\n");
            manifest.write("Generado: " + now + "\n");
            manifest.write("Tablas incluidas: " + TABLES.size() + "\n");
            manifest.flush();
            zip.closeEntry();
        }
    }

    private static List<String> columns(Connection connection, String table) throws SQLException {
        List<String> columns = new ArrayList<>();
        try (var rs = connection.getMetaData().getColumns(null, "CERTIFICADOS", table, "%")) {
            while (rs.next()) {
                columns.add(rs.getString("COLUMN_NAME"));
            }
        }
        return columns;
    }

    private static void writeCsv(Connection connection, Writer writer, String table, List<String> columns)
            throws SQLException, IOException {
        String columnList = String.join(", ", columns.stream().map(name -> "\"" + name + "\"").toList());
        // Identificadores desde la lista fija TABLES y DatabaseMetaData del esquema CERTIFICADOS (sin entrada externa).
        String sql = "SELECT " + columnList + " FROM CERTIFICADOS." + table;
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) { // nosemgrep: java.lang.security.audit.formatted-sql-string.formatted-sql-string
            writeRow(writer, columns);
            int count = 0;
            while (rs.next()) {
                ResultSetMetaData meta = rs.getMetaData();
                List<String> values = new ArrayList<>(columns.size());
                for (int i = 1; i <= columns.size(); i++) {
                    values.add(cell(rs, meta.getColumnType(i), i));
                }
                writeRow(writer, values);
                count++;
                if (count % 500 == 0) {
                    writer.flush();
                }
            }
        }
    }

    private static String cell(ResultSet rs, int type, int index) throws SQLException {
        if (type == Types.CLOB || type == Types.NCLOB) {
            return rs.getString(index);
        }
        if (type == Types.BLOB) {
            byte[] bytes = rs.getBytes(index);
            return bytes == null ? null : Base64.getEncoder().encodeToString(bytes);
        }
        if (type == Types.DATE) {
            java.sql.Date date = rs.getDate(index);
            return date == null ? null : date.toLocalDate().toString();
        }
        if (type == Types.TIMESTAMP) {
            Timestamp timestamp = rs.getTimestamp(index);
            return timestamp == null ? null : timestamp.toLocalDateTime().toString();
        }
        Object value = rs.getObject(index);
        return value == null ? null : value.toString();
    }

    private static void writeRow(Writer writer, List<String> values) throws IOException {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                line.append(',');
            }
            line.append(escape(values.get(i)));
        }
        line.append('\n');
        writer.write(line.toString());
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n")
                || value.contains("\r") || value.startsWith(" ") || value.endsWith(" ");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
