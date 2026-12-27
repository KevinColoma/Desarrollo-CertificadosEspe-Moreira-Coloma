/**
 * Archivo: MyCertificateRepository.java. Modulo: certificados.
 * Puerto de consulta de certificados propios emitidos.
 */
package ec.edu.espe.sigi.certificates.core.repository.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.MyCertificateDTO;

import java.util.List;

public interface MyCertificateRepository {
    record Search(MyCertificateDTO.Kind kind, String query, Integer year, int page, int size) {}

    List<MyCertificateDTO.Item> findByOwner(long ownerPersonId, Search search);

    long countByOwner(long ownerPersonId, Search search);
}
