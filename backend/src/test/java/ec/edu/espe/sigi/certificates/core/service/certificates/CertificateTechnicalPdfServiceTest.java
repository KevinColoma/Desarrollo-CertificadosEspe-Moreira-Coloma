/**
 * Archivo: CertificateTechnicalPdfServiceTest.java. Modulo: certificados.
 * Verifica reutilizacion de consulta autorizada y rechazo antes de generar bytes.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapperImpl;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CertificateTechnicalPdfServiceTest {
    private final InternalRequestQueryService queries = mock(InternalRequestQueryService.class);
    private final CertificatePdfGenerator generator = mock(CertificatePdfGenerator.class);
    private final CertificateTechnicalPdfService service = new CertificateTechnicalPdfService(
            queries, new CertificateDocumentMapperImpl(), generator);

    @Test void requiresAnAssociatedCertificateEvenIfTheStoredStatusIsIssued() {
        when(queries.detail(9101)).thenReturn(new InternalRequestResponseDTO(9101, 8101, "EMITIDA", null, null));
        assertThatThrownBy(() -> service.generate(9101)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(generator);
    }

    @Test void doesNotGenerateWhenTheExistingQueryServiceDeniesAccess() {
        when(queries.detail(9101)).thenThrow(new AccessDeniedException("not authorized"));
        assertThatThrownBy(() -> service.generate(9101)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(generator);
    }
}
