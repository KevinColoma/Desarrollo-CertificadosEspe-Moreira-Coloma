/**
 * Archivo: AdminCatalogController.java. Modulo: certificados.
 * Endpoints del panel para catalogos e importacion CSV.
 */
package ec.edu.espe.sigi.certificates.core.controller.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.CatalogDTO;
import ec.edu.espe.sigi.certificates.core.service.admin.CatalogService;
import ec.edu.espe.sigi.certificates.security.LocalAccessControl;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1.0/private/admin/catalogs")
public class AdminCatalogController {

    private final CatalogService service;

    public AdminCatalogController(CatalogService service) {
        this.service = service;
    }

    @GetMapping
    public List<CatalogDTO.CatalogView> list() {
        return service.list();
    }

    @PostMapping("/{code}/items")
    public CatalogDTO.CatalogView upsertItem(@PathVariable String code,
                                             @RequestBody CatalogDTO.ItemRequest request,
                                             HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.upsertItem(code, request, actor, http.getRemoteAddr());
    }

    @PutMapping("/{code}/items/{itemId}")
    public CatalogDTO.CatalogView updateItem(@PathVariable String code, @PathVariable long itemId,
                                             @RequestBody CatalogDTO.ItemRequest request,
                                             HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.updateItem(code, itemId, request, actor, http.getRemoteAddr());
    }

    @PostMapping("/{code}/import")
    public CatalogDTO.ImportResult importCsv(@PathVariable String code,
                                             @RequestBody CatalogDTO.ImportRequest request,
                                             HttpServletRequest http) {
        var actor = LocalAccessControl.current().username();
        return service.importCsv(code, request == null ? null : request.csv(), actor, http.getRemoteAddr());
    }
}
