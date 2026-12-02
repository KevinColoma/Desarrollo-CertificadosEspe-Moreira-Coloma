/**
 * Archivo: InternalRequestSearch.java. Modulo: certificados.
 * Representa la pagina solicitada y el filtro opcional por participacion.
 */
package ec.edu.espe.sigi.certificates.core.model.requests;

public record InternalRequestSearch(Long participationId, int page, int size) {

    public long offset() {
        return (long) page * size;
    }
}
