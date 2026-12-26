/**
 * Archivo: CatalogRepository.java. Modulo: certificados.
 * Acceso JDBC a CATALOGO y CATALOGO_ITEM del esquema CERTIFICADOS.
 */
package ec.edu.espe.sigi.certificates.core.repository.admin;

import ec.edu.espe.sigi.certificates.core.dto.admin.CatalogDTO.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class CatalogRepository {

    private final JdbcTemplate jdbc;

    public CatalogRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public List<CatalogView> findAll() {
        Map<Long, List<ItemView>> items = new HashMap<>();
        jdbc.query("""
                SELECT id_catalogo, id_catalogo_item, codigo, valor, orden, estado
                FROM CERTIFICADOS.CATALOGO_ITEM ORDER BY orden, valor
                """, rs -> {
            items.computeIfAbsent(rs.getLong(1), key -> new ArrayList<>())
                    .add(new ItemView(rs.getLong(2), rs.getString(3), rs.getString(4),
                            rs.getInt(5), rs.getString(6)));
        });
        return jdbc.query("""
                SELECT id_catalogo, codigo, nombre, descripcion FROM CERTIFICADOS.CATALOGO ORDER BY nombre
                """, (rs, row) -> new CatalogView(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4), items.getOrDefault(rs.getLong(1), List.of())));
    }

    public Optional<CatalogView> findByCode(String code) {
        return findAll().stream().filter(catalog -> catalog.code().equalsIgnoreCase(code)).findFirst();
    }

    public Optional<ItemView> findItem(long catalogId, long itemId) {
        return jdbc.query("""
                SELECT id_catalogo_item, codigo, valor, orden, estado
                FROM CERTIFICADOS.CATALOGO_ITEM WHERE id_catalogo = ? AND id_catalogo_item = ?
                """, (rs, row) -> new ItemView(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getInt(4), rs.getString(5)), catalogId, itemId).stream().findFirst();
    }

    public boolean itemExists(long catalogId, String code) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM CERTIFICADOS.CATALOGO_ITEM WHERE id_catalogo = ? AND codigo = ?
                """, Long.class, catalogId, code);
        return count != null && count > 0;
    }

    public void insertItem(long catalogId, String code, String value, int order) {
        jdbc.update("""
                INSERT INTO CERTIFICADOS.CATALOGO_ITEM (id_catalogo, codigo, valor, orden, estado)
                VALUES (?, ?, ?, ?, 'ACTIVO')
                """, catalogId, code, value, order);
    }

    public int updateItemByCode(long catalogId, String code, String value, int order) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.CATALOGO_ITEM SET valor = ?, orden = ?, estado = 'ACTIVO'
                WHERE id_catalogo = ? AND codigo = ?
                """, value, order, catalogId, code);
    }

    public int updateItem(long catalogId, long itemId, String value, int order, String status) {
        return jdbc.update("""
                UPDATE CERTIFICADOS.CATALOGO_ITEM SET valor = ?, orden = ?, estado = ?
                WHERE id_catalogo = ? AND id_catalogo_item = ?
                """, value, order, status, catalogId, itemId);
    }
}
