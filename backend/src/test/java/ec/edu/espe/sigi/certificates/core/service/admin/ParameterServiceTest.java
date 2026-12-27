/**
 * Archivo: ParameterServiceTest.java. Modulo: certificados.
 * Pruebas de lectura, validacion por dominio y auditoria de parametros del sistema.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.ParameterDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.admin.ParameterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParameterServiceTest {

    @Mock
    private ParameterRepository repository;
    @Mock
    private AuditService audit;
    @Mock
    private CertificateTemplateService templates;

    private ParameterService service;

    @BeforeEach
    void setUp() {
        service = new ParameterService(repository, audit, templates);
    }

    private static ParameterDTO parameter(String key, String type, String value) {
        return new ParameterDTO(key, value, "desc", type, LocalDateTime.of(2026, 1, 1, 0, 0), "admin");
    }

    @Test
    void readsValuesWithFallbacksAndParsesNumbersAndBooleans() {
        when(repository.find("A")).thenReturn(Optional.of(parameter("A", "TEXTO", " 5 ")));
        when(repository.find("B")).thenReturn(Optional.of(parameter("B", "TEXTO", "FALSE")));
        when(repository.find("EMPTY")).thenReturn(Optional.of(parameter("EMPTY", "TEXTO", "   ")));
        when(repository.find("MISSING")).thenReturn(Optional.empty());

        assertEquals(" 5 ", service.value("A", "fallback"));
        assertEquals("fallback", service.value("EMPTY", "fallback"));
        assertEquals("fallback", service.value("MISSING", "fallback"));
        assertEquals(5, service.intValue("A", 9));
        assertEquals(9, service.intValue("B", 9));
        assertEquals(9, service.intValue("MISSING", 9));
        assertFalse(service.booleanValue("B", true));
        assertTrue(service.booleanValue("MISSING", true));
        assertFalse(service.booleanValue("MISSING", false));
        when(repository.findAll()).thenReturn(List.of(parameter("A", "TEXTO", "5")));
        assertEquals(1, service.list().size());
    }

    @Test
    void updateRejectsMissingBlankAndUnknownParameters() {
        when(repository.find("NOPE")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.update("NOPE", "x", "admin", "ip"));

        when(repository.find("K")).thenReturn(Optional.of(parameter("K", "TEXTO", "v")));
        assertThrows(BusinessException.class, () -> service.update("K", null, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update("K", "   ", "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update("K", "x".repeat(501), "admin", "ip"));

        when(repository.update("K", "x", "admin")).thenReturn(0);
        assertThrows(ResourceNotFoundException.class, () -> service.update("K", "x", "admin", "ip"));
        verify(audit, never()).writeEvent("admin", null, "PARAMETRO_ACTUALIZADO", "PARAMETRO_SISTEMA", "K",
                "Valor actualizado de v a x", "ip");
    }

    @Test
    void updateValidatesTypesAndAuditsChanges() {
        when(repository.find("NUM")).thenReturn(Optional.of(parameter("NUM", "NUMERO", "1")));
        when(repository.update("NUM", "10", "admin")).thenReturn(1);
        service.update("NUM", " 10 ", "admin", "ip");
        verify(repository).update("NUM", "10", "admin");
        assertThrows(BusinessException.class, () -> service.update("NUM", "x", "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update("NUM", "-1", "admin", "ip"));

        when(repository.find("BOOL")).thenReturn(Optional.of(parameter("BOOL", "BOOLEANO", "false")));
        when(repository.update("BOOL", "true", "admin")).thenReturn(1);
        service.update("BOOL", "TRUE", "admin", "ip");
        assertThrows(BusinessException.class, () -> service.update("BOOL", "maybe", "admin", "ip"));

        when(repository.find("TXT")).thenReturn(Optional.of(parameter("TXT", "TEXTO", "old")));
        when(repository.update("TXT", "new", "admin")).thenReturn(1);
        service.update("TXT", " new ", "admin", "ip");
        verify(repository).update("TXT", "new", "admin");
        verify(audit).writeEvent("admin", null, "PARAMETRO_ACTUALIZADO", "PARAMETRO_SISTEMA", "TXT",
                "Valor actualizado de old a new", "ip");
    }

    @Test
    void updateValidatesDomainRules() {
        when(repository.update("CERTIFICADO_PREFIJO", "CERTX", "admin")).thenReturn(1);
        when(repository.find("CERTIFICADO_PREFIJO")).thenReturn(
                Optional.of(parameter("CERTIFICADO_PREFIJO", "TEXTO", "CERT")));
        service.update("CERTIFICADO_PREFIJO", "certx", "admin", "ip");
        verify(repository).update("CERTIFICADO_PREFIJO", "CERTX", "admin");
        assertThrows(BusinessException.class, () -> service.update("CERTIFICADO_PREFIJO", "a b", "admin", "ip"));

        assertDomain("CERTIFICADO_MAX_GRUPAL", "1", "1", "0", "101", "x");
        assertDomain("SEGURIDAD_MAX_INTENTOS", "20", "20", "0", "21", "x");
        assertDomain("SEGURIDAD_BLOQUEO_MINUTOS", "1440", "1440", "0", "1441", "x");
        assertDomain("SEGURIDAD_LONGITUD_MINIMA_CLAVE", "8", "8", "7", "101", "x");

        when(repository.find("PLANTILLA_ACTIVA")).thenReturn(Optional.of(parameter("PLANTILLA_ACTIVA", "TEXTO", "V6")));
        when(templates.existsTemplateCode("V6")).thenReturn(true);
        when(repository.update("PLANTILLA_ACTIVA", "V6", "admin")).thenReturn(1);
        assertEquals("V6", service.update("PLANTILLA_ACTIVA", "v6", "admin", "ip").value());
        verify(templates).refresh();
        when(templates.existsTemplateCode("OTRA")).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.update("PLANTILLA_ACTIVA", "otra", "admin", "ip"));
    }

    private void assertDomain(String key, String valid, String normalized, String low, String high, String invalid) {
        when(repository.find(key)).thenReturn(Optional.of(parameter(key, "NUMERO", "10")));
        when(repository.update(key, normalized, "admin")).thenReturn(1);
        service.update(key, valid, "admin", "ip");
        verify(repository).update(key, normalized, "admin");
        assertThrows(BusinessException.class, () -> service.update(key, low, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update(key, high, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.update(key, invalid, "admin", "ip"));
    }

    @Test
    void updateDomainRejectsNonNumericValuesForTextBoxParameters() {
        when(repository.find("CERTIFICADO_MAX_GRUPAL")).thenReturn(
                Optional.of(parameter("CERTIFICADO_MAX_GRUPAL", "TEXTO", "50")));
        assertThrows(BusinessException.class,
                () -> service.update("CERTIFICADO_MAX_GRUPAL", "no-numero", "admin", "ip"));
        assertThrows(BusinessException.class,
                () -> service.update("CERTIFICADO_MAX_GRUPAL", "0", "admin", "ip"));
    }

}
