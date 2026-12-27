/**
 * Archivo: CatalogServiceTest.java. Modulo: certificados.
 * Pruebas unitarias de catalogos administrables e importacion CSV.
 */
package ec.edu.espe.sigi.certificates.core.service.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.CatalogDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.admin.CatalogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {

    @Mock
    private CatalogRepository repository;
    @Mock
    private AuditService audit;

    private CatalogService service;
    private final CatalogDTO.CatalogView catalog = new CatalogDTO.CatalogView(1L, "DEPARTAMENTO", "Departamentos",
            "Departamentos académicos", List.of());

    @BeforeEach
    void setUp() {
        service = new CatalogService(repository, audit);
        lenient().when(repository.findByCode("DEPARTAMENTO")).thenReturn(Optional.of(catalog));
    }

    @Test
    void importCsvInsertsNewItemsAndUpdatesExistingOnes() {
        when(repository.itemExists(1L, "SISTEMAS")).thenReturn(false);
        when(repository.itemExists(1L, "COMPUTACION")).thenReturn(true);

        var result = service.importCsv("DEPARTAMENTO",
                "CODIGO,VALOR,ORDEN\nSISTEMAS,Departamento de Sistemas,9\nCOMPUTACION,Computación,1\n\n# comentario",
                "admin", "127.0.0.1");

        assertEquals(1, result.inserted());
        assertEquals(1, result.updated());
        assertEquals(2, result.total());
        verify(repository).insertItem(1L, "SISTEMAS", "Departamento de Sistemas", 9);
        verify(repository).updateItemByCode(1L, "COMPUTACION", "Computación", 1);
        verify(audit).writeEvent("admin", null, "CATALOGO_IMPORTADO", "CATALOGO", "DEPARTAMENTO",
                "Insertados 1, actualizados 1", "127.0.0.1");
    }

    @Test
    void importCsvRejectsMalformedRowsAndInvalidCodes() {
        assertThrows(BusinessException.class, () -> service.importCsv("DEPARTAMENTO",
                "SOLO_UN_VALOR", "admin", "127.0.0.1"));
        assertThrows(BusinessException.class, () -> service.importCsv("DEPARTAMENTO",
                "CODIGO,VALOR,ORDEN\nminúsculas,Valor,1", "admin", "127.0.0.1"));
        assertThrows(BusinessException.class, () -> service.importCsv("DEPARTAMENTO",
                "CODIGO,VALOR,ORDEN\nSISTEMAS,Valor,no-es-numero", "admin", "127.0.0.1"));
        assertThrows(BusinessException.class, () -> service.importCsv("DEPARTAMENTO", "   ", "admin", "127.0.0.1"));
        verify(repository, never()).insertItem(anyLong(), anyString(), anyString(), anyInt());
    }

    @Test
    void upsertItemValidatesCodeAndValue() {
        var failure = assertThrows(BusinessException.class,
                () -> service.upsertItem("DEPARTAMENTO",
                        new CatalogDTO.ItemRequest("código", "Valor", 1, null), "admin", "127.0.0.1"));
        assertTrue(failure.getMessage().contains("código del ítem"));
        verify(repository, never()).insertItem(anyLong(), anyString(), anyString(), anyInt());
    }

    @Test
    void listAndUpsertItemSupportCreateUpdateAndValidation() {
        when(repository.findAll()).thenReturn(List.of(catalog));
        assertEquals(1, service.list().size());

        when(repository.itemExists(1L, "NUEVO")).thenReturn(false);
        service.upsertItem("DEPARTAMENTO", new CatalogDTO.ItemRequest("nuevo", "Valor", null, null), "admin", "ip");
        verify(repository).insertItem(1L, "NUEVO", "Valor", 0);

        when(repository.itemExists(1L, "SISTEMAS")).thenReturn(true);
        service.upsertItem("DEPARTAMENTO", new CatalogDTO.ItemRequest("SISTEMAS", "Otro", 5, null), "admin", "ip");
        verify(repository).updateItemByCode(1L, "SISTEMAS", "Otro", 5);
        verify(audit).writeEvent("admin", null, "CATALOGO_ITEM_CREADO", "CATALOGO_ITEM", "DEPARTAMENTO:NUEVO",
                "Valor: Valor", "ip");

        assertThrows(BusinessException.class,
                () -> service.upsertItem("DEPARTAMENTO", null, "admin", "ip"));
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.upsertItem(" ", new CatalogDTO.ItemRequest("A", "B", 1, null), "admin", "ip"));
        when(repository.findByCode("OTRO")).thenReturn(Optional.empty());
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.upsertItem("OTRO", new CatalogDTO.ItemRequest("A", "B", 1, null), "admin", "ip"));
    }

    @Test
    void updateItemValidatesExistenceRequestStatusAndResult() {
        when(repository.findItem(1L, 10L)).thenReturn(Optional.empty());
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.updateItem("DEPARTAMENTO", 10L, new CatalogDTO.ItemRequest("A", "B", 1, "ACTIVO"), "admin", "ip"));

        when(repository.findItem(1L, 10L)).thenReturn(Optional.of(new CatalogDTO.ItemView(10L, "A", "B", 1, "ACTIVO")));
        assertThrows(BusinessException.class, () -> service.updateItem("DEPARTAMENTO", 10L, null, "admin", "ip"));
        assertThrows(BusinessException.class, () -> service.updateItem("DEPARTAMENTO", 10L,
                new CatalogDTO.ItemRequest("A", "B", 1, "OTRO"), "admin", "ip"));
        when(repository.updateItem(1L, 10L, "B", 0, "ACTIVO")).thenReturn(0);
        assertThrows(ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException.class,
                () -> service.updateItem("DEPARTAMENTO", 10L, new CatalogDTO.ItemRequest("A", "B", null, " "), "admin", "ip"));
        when(repository.updateItem(1L, 10L, "B", 3, "INACTIVO")).thenReturn(1);
        service.updateItem("DEPARTAMENTO", 10L, new CatalogDTO.ItemRequest("A", " B ", 3, "inactivo"), "admin", "ip");
        verify(audit).writeEvent("admin", null, "CATALOGO_ITEM_ACTUALIZADO", "CATALOGO_ITEM", "DEPARTAMENTO:10",
                "Valor: B · INACTIVO", "ip");
    }

    @Test
    void importCsvRejectsEmptyCsvEmptyRowsAndTooManyRows() {
        assertThrows(BusinessException.class, () -> service.importCsv("DEPARTAMENTO", "# solo comentario", "admin", "ip"));
        StringBuilder csv = new StringBuilder("CODIGO,VALOR,ORDEN\n");
        for (int i = 0; i <= 500; i++) {
            csv.append("C").append(i).append(",Valor ").append(i).append(",1\n");
        }
        when(repository.itemExists(eq(1L), anyString())).thenReturn(false);
        assertThrows(BusinessException.class, () -> service.importCsv("DEPARTAMENTO", csv.toString(), "admin", "ip"));
    }

}
