/**
 * Archivo: CertificateTemplateServiceTest.java. Modulo: certificados.
 * Pruebas unitarias de la plantilla HTML activa, su cache y las validaciones de edicion.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.TemplateDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.administration.TemplateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CertificateTemplateServiceTest {

    private static final String VALID = "<html><body>{{content}} {{footerNotice}} {{identifier}} {{density}}</body></html>";

    @Mock
    private TemplateRepository repository;
    @Mock
    private AuditService audit;

    private CertificateTemplateService service;

    @BeforeEach
    void setUp() {
        service = new CertificateTemplateService(repository, audit);
    }

    @Test
    void fallsBackToClasspathTemplateWhenDatabaseHasNoActiveTemplate() {
        when(repository.findActive()).thenReturn(Optional.empty());

        String html = service.activeTemplateHtml();

        assertTrue(html.contains("{{content}}"));
        assertTrue(html.contains("{{footerNotice}}"));
        assertTrue(html.contains("{{identifier}}"));
        assertTrue(html.contains("{{density}}"));

        service.activeTemplateHtml();
        verify(repository, times(1)).findActive();
    }

    @Test
    void updateRejectsTemplateWithoutRequiredTokens() {
        var failure = assertThrows(BusinessException.class, () -> service.update(1L,
                new TemplateDTO.UpdateRequest("v7", "<html><body>{{content}}</body></html>"), "admin", "127.0.0.1"));
        assertTrue(failure.getMessage().contains("{{footerNotice}}"));
        verify(repository, never()).updateContent(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void updateRejectsScriptsAndEventHandlers() {
        assertThrows(BusinessException.class, () -> service.update(1L,
                new TemplateDTO.UpdateRequest("v7", VALID + "<script>alert(1)</script>"), "admin", "127.0.0.1"));
        assertThrows(BusinessException.class, () -> service.update(1L,
                new TemplateDTO.UpdateRequest("v7", VALID.replace("<body>", "<body onload=\"x()\">")),
                "admin", "127.0.0.1"));
        verify(repository, never()).updateContent(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void updatePersistsTemplateInvalidatesCacheAndAudits() {
        service.activeTemplateHtml();
        when(repository.updateContent(1L, "v7", VALID, "admin")).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(new TemplateDTO.Detail(1L, "CERTIFICADO_INVESTIGACION",
                "Certificado", "v7", "ACTIVA", null, null, "admin", VALID)));
        when(repository.findActive()).thenReturn(Optional.of(new TemplateDTO.Detail(1L, "CERTIFICADO_INVESTIGACION",
                "Certificado", "v7", "ACTIVA", null, null, "admin", VALID)));

        var detail = service.update(1L, new TemplateDTO.UpdateRequest(" v7 ", VALID), "admin", "127.0.0.1");

        assertEquals("v7", detail.version());
        assertEquals(VALID, service.activeTemplateHtml());
        verify(repository, times(2)).findActive();
        verify(audit).record("admin", null, "PLANTILLA_ACTUALIZADA", "PLANTILLA_CERTIFICADO", "1",
                "Versión v7", "127.0.0.1");
    }
}
