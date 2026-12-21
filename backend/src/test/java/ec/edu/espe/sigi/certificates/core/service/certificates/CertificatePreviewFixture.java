/**
 * Archivo: CertificatePreviewFixture.java. Modulo: certificados.
 * Exporta exclusivamente la vista tecnica sintetica del fixture existente.
 * Entrada solo de pruebas; sin parametros de negocio, red, Oracle ni escaneo Spring.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO.CertificateSummary;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapperImpl;

import java.time.OffsetDateTime;
import java.util.Arrays;

public final class CertificatePreviewFixture {

    public static void main(String[] args) {
        if (!Arrays.equals(args, new String[]{"--synthetic-only"})) {
            throw new IllegalArgumentException("Only the synthetic preview fixture is supported.");
        }
        // Mismos metadatos de src/test/resources/requests/sigi4c-http-fixture.sql.
        var request = new InternalRequestResponseDTO(9101, 8101, "EMITIDA",
                OffsetDateTime.parse("2026-01-02T10:00:00.123456-05:00"),
                new CertificateSummary(9501, "SYNTHETIC-6A-CERT",
                        OffsetDateTime.parse("2026-01-03T12:00:00-05:00")));
        var metadata = new CertificateDocumentMapperImpl().toMetadata(request);
        System.out.print(new CertificatePreviewRenderer().render(metadata));
    }
}
