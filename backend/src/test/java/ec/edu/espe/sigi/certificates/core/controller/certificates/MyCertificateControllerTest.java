/**
 * Archivo: MyCertificateControllerTest.java. Modulo: certificados.
 * Pruebas del endpoint paginado de certificados propios y su cache no-store.
 */
package ec.edu.espe.sigi.certificates.core.controller.certificates;

import ec.edu.espe.sigi.certificates.core.dto.certificates.MyCertificateDTO;
import ec.edu.espe.sigi.certificates.core.service.certificates.MyCertificateService;
import org.junit.jupiter.api.Test;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MyCertificateControllerTest {

    @Test
    void listsOwnCertificatesPagedAndWithoutCaching() {
        MyCertificateService service = mock(MyCertificateService.class);
        var items = List.of(new MyCertificateDTO.Item(MyCertificateDTO.Kind.GRUPAL, 4L, "CERT-GRUPAL-4",
                LocalDateTime.of(2026, 6, 1, 10, 0), null, null, 2L));
        var page = new MyCertificateDTO.Page(items, 0, 10, 1L, 1L);
        when(service.list(0, 10, "GRUPAL", "cert", 2026)).thenReturn(page);

        var response = new MyCertificateController(service).list(0, 10, "GRUPAL", "cert", 2026);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(page, response.getBody());
        assertEquals(CacheControl.noStore().getHeaderValue(), response.getHeaders().getCacheControl());
    }
}
