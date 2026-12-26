/**
 * Archivo: CatalogDTO.java. Modulo: certificados.
 * Contratos de catalogos administrables e importacion CSV.
 */
package ec.edu.espe.sigi.certificates.core.dto.admin;

import java.util.List;

public final class CatalogDTO {

    private CatalogDTO() {
    }

    public record ItemView(long id, String code, String value, int order, String status) {
    }

    public record CatalogView(long id, String code, String name, String description, List<ItemView> items) {
    }

    public record ItemRequest(String code, String value, Integer order, String status) {
    }

    public record ImportRequest(String csv) {
    }

    public record ImportResult(int inserted, int updated, int total) {
    }
}
