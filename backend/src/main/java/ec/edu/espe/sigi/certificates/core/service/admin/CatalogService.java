/**
 * Archivo: CatalogService.java. Modulo: certificados.
 * Administra catalogos del sistema y la importacion masiva CSV de sus items.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.CatalogDTO.*;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.admin.CatalogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class CatalogService {

    private static final Pattern CODE = Pattern.compile("[A-Z0-9_]{1,60}");
    private static final int MAX_IMPORT_ROWS = 500;

    private final CatalogRepository repository;
    private final AuditService audit;

    public CatalogService(CatalogRepository repository, AuditService audit) {
        this.repository = repository;
        this.audit = audit;
    }

    public List<CatalogView> list() {
        return repository.findAll();
    }

    @Transactional
    public CatalogView upsertItem(String catalogCode, ItemRequest request, String actor, String ip) {
        var catalog = requireCatalog(catalogCode);
        if (request == null) {
            throw new BusinessException("Indica el código y el valor del ítem.");
        }
        String code = normalizeCode(request.code());
        String value = validateValue(request.value());
        int order = request.order() == null ? 0 : request.order();
        boolean created = !repository.itemExists(catalog.id(), code);
        if (created) {
            repository.insertItem(catalog.id(), code, value, order);
        } else {
            repository.updateItemByCode(catalog.id(), code, value, order);
        }
        audit.writeEvent(actor, null, created ? "CATALOGO_ITEM_CREADO" : "CATALOGO_ITEM_ACTUALIZADO",
                "CATALOGO_ITEM", catalog.code() + ":" + code, "Valor: " + value, ip);
        return requireCatalog(catalogCode);
    }

    @Transactional
    public CatalogView updateItem(String catalogCode, long itemId, ItemRequest request, String actor, String ip) {
        var catalog = requireCatalog(catalogCode);
        repository.findItem(catalog.id(), itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Ítem de catálogo no encontrado."));
        if (request == null) {
            throw new BusinessException("Indica el valor y el estado del ítem.");
        }
        String value = validateValue(request.value());
        int order = request.order() == null ? 0 : request.order();
        String status = request.status() == null || request.status().isBlank() ? "ACTIVO"
                : request.status().trim().toUpperCase(Locale.ROOT);
        if (!"ACTIVO".equals(status) && !"INACTIVO".equals(status)) {
            throw new BusinessException("Estado de ítem no válido.");
        }
        if (repository.updateItem(catalog.id(), itemId, value, order, status) != 1) {
            throw new ResourceNotFoundException("Ítem de catálogo no encontrado.");
        }
        audit.writeEvent(actor, null, "CATALOGO_ITEM_ACTUALIZADO", "CATALOGO_ITEM",
                catalog.code() + ":" + itemId, "Valor: " + value + " · " + status, ip);
        return requireCatalog(catalogCode);
    }

    @Transactional
    public ImportResult importCsv(String catalogCode, String csv, String actor, String ip) {
        var catalog = requireCatalog(catalogCode);
        if (csv == null || csv.isBlank()) {
            throw new BusinessException("El contenido CSV es obligatorio.");
        }
        String[] lines = csv.split("\\r?\\n");
        int inserted = 0;
        int updated = 0;
        int rowNumber = 0;
        int processed = 0;
        for (String rawLine : lines) {
            rowNumber++;
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (processed == 0 && line.toUpperCase(Locale.ROOT).startsWith("CODIGO,")) {
                continue;
            }
            processed++;
            if (processed > MAX_IMPORT_ROWS) {
                throw new BusinessException("La importación admite como máximo " + MAX_IMPORT_ROWS + " filas.");
            }
            String[] parts = line.split(",", -1);
            if (parts.length < 2 || parts.length > 3) {
                throw new BusinessException("Fila " + rowNumber + ": se esperaba CODIGO,VALOR[,ORDEN].");
            }
            String code = normalizeCode(parts[0].trim());
            String value = validateValue(parts[1].trim());
            int order = 0;
            if (parts.length == 3 && !parts[2].trim().isEmpty()) {
                try {
                    order = Integer.parseInt(parts[2].trim());
                } catch (NumberFormatException invalid) {
                    throw new BusinessException("Fila " + rowNumber + ": el orden debe ser un número entero.");
                }
            }
            if (repository.itemExists(catalog.id(), code)) {
                repository.updateItemByCode(catalog.id(), code, value, order);
                updated++;
            } else {
                repository.insertItem(catalog.id(), code, value, order);
                inserted++;
            }
        }
        if (inserted + updated == 0) {
            throw new BusinessException("El CSV no contiene filas para importar.");
        }
        audit.writeEvent(actor, null, "CATALOGO_IMPORTADO", "CATALOGO", catalog.code(),
                "Insertados " + inserted + ", actualizados " + updated, ip);
        return new ImportResult(inserted, updated, inserted + updated);
    }

    private CatalogView requireCatalog(String code) {
        if (code == null || code.isBlank()) {
            throw new ResourceNotFoundException("Catálogo no encontrado.");
        }
        return repository.findByCode(code.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Catálogo no encontrado."));
    }

    private static String normalizeCode(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new BusinessException("El código del ítem debe usar mayúsculas, números o guion bajo (máximo 60).");
        }
        return normalized;
    }

    private static String validateValue(String value) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty() || normalized.length() > 255) {
            throw new BusinessException("El valor del ítem es obligatorio y admite hasta 255 caracteres.");
        }
        return normalized;
    }
}
