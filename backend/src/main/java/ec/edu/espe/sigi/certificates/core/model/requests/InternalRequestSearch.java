/**
 * Archivo: InternalRequestSearch.java. Modulo: certificados.
 * Representa pagina y filtros de consulta; issuedOnly no concede ni realiza emision.
 */
package ec.edu.espe.sigi.certificates.core.model.requests;

public record InternalRequestSearch(Long participationId, int page, int size, boolean issuedOnly) {

    public InternalRequestSearch(Long participationId, int page, int size) {
        this(participationId, page, size, false);
    }

    public long offset() {
        return (long) page * size;
    }
}
