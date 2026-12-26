/**
 * Archivo: DirectorDashboardFixtureTest.java. Modulo: certificados.
 * Verifica ocho proyectos H2, KPI reales y conservacion exacta de los escenarios previos.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.dto.administration.DirectorDemoDTO;
import ec.edu.espe.sigi.certificates.core.repository.administration.JdbcDirectorDemoRepository;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.time.OffsetDateTime;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class DirectorDashboardFixtureTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    private Sigi4cGroupedCertificateRepository grouped;

    @BeforeEach void open() throws Exception {
        store = new Sigi4cHttpStore();
        grouped = new Sigi4cGroupedCertificateRepository(store.owner);
        jdbc = new JdbcTemplate(store.owner);
    }
    @AfterEach void close() { if (store != null) store.close(); }
    private void loadDashboard() {
        new ResourceDatabasePopulator(new ClassPathResource("requests/director-demo-fixture.sql")).execute(store.owner);
    }

    @Test void fixtureHasExactlyEightProjectsInFiveDepartmentsWithCoherentStoredStates() {
        loadDashboard();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION", Long.class)).isEqualTo(8);
        assertThat(jdbc.queryForList("""
                SELECT estado || ':' || COUNT(*) FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION
                GROUP BY estado ORDER BY estado
                """, String.class)).containsExactly("CERRADO:2", "EN_EJECUCION:4", "LIQUIDADO:2");
        assertThat(jdbc.queryForList("""
                SELECT d.department || ':' || COUNT(*)
                FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION p
                JOIN SIGI4C_OWNER.DEMO_PROJECT_DEPARTMENT d ON d.id_proyecto=p.id_proyecto
                GROUP BY d.department ORDER BY d.department
                """, String.class)).containsExactly(
                "Computación:2", "Eléctrica:2", "Exactas:1", "Mecánica:2", "Seguridad:1");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION
                WHERE fecha_fin < fecha_inicio OR fecha_liquidacion < fecha_fin
                   OR (estado='LIQUIDADO' AND (fecha_fin IS NULL OR fecha_liquidacion IS NULL))
                   OR (estado IN ('EN_CIERRE','CERRADO') AND fecha_fin IS NULL)
                   OR (estado='EN_EJECUCION' AND fecha_liquidacion IS NOT NULL)
                """, Long.class)).isZero();
        assertThat(jdbc.queryForList("""
                SELECT id_proyecto FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION ORDER BY id_proyecto
                """, Long.class)).containsExactly(8801L, 8802L, 8811L, 8812L, 8813L, 8814L, 8815L, 8817L);
    }

    @Test void dashboardUsesStoredCountsAndDoesNotClassifyClosingProjectsAsFinishedOrOngoing() {
        loadDashboard();
        var repository = new JdbcDirectorDemoRepository(store.owner);
        var data = repository.dashboard();
        assertThat(data.totalProjects()).isEqualTo(8);
        assertThat(data.finishedProjects()).isEqualTo(4);
        assertThat(data.ongoingProjects()).isEqualTo(4);
        assertThat(data.totalProjects() - data.finishedProjects() - data.ongoingProjects()).isZero();
        assertThat(data.departments()).hasSize(5);
        assertThat(data.departments().stream().mapToLong(item -> item.projects()).sum()).isEqualTo(8);
        // EN_CIERRE sigue soportado aunque el fixture de presentacion no lo utilice.
        jdbc.update("UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION SET estado='EN_CIERRE' WHERE id_proyecto=8811");
        assertThat(repository.dashboard().ongoingProjects()).isEqualTo(3);
        assertThat(repository.dashboard().finishedProjects()).isEqualTo(4);
        assertThat(repository.dashboard().totalProjects()).isEqualTo(8);
        jdbc.update("UPDATE SIGI4C_OWNER.PROYECTO_INVESTIGACION SET estado='EN_EJECUCION' WHERE id_proyecto=8811");
        assertThat(repository.dashboard().ongoingProjects()).isEqualTo(4);
        assertThat(repository.dashboard().finishedProjects()).isEqualTo(4);
        assertThat(repository.dashboard().totalProjects()).isEqualTo(8);
    }

    @Test void dashboardCountsAllResearchCategoriesAndKeepsQualityIndicatorsConsistent() {
        loadDashboard();
        var data = new JdbcDirectorDemoRepository(store.owner).dashboard();
        assertThat(data.categories()).extracting(DirectorDemoDTO.CategoryKpi::key)
                .containsExactly("PROYECTOS", "LIBROS", "PUBLICACIONES", "GRUPOS", "REDES");
        var byKey = data.categories().stream().collect(java.util.stream.Collectors.toMap(
                DirectorDemoDTO.CategoryKpi::key, DirectorDemoDTO.CategoryKpi::total));
        assertThat(byKey).containsEntry("PROYECTOS", 8L).containsEntry("LIBROS", 7L)
                .containsEntry("PUBLICACIONES", 13L).containsEntry("GRUPOS", 4L).containsEntry("REDES", 3L);
        assertThat(data.categories().get(2).details()).extracting(DirectorDemoDTO.Metric::label)
                .containsExactly("En Q1–Q2", "Con DOI");
        assertThat(data.publicationsByYear().stream().mapToLong(DirectorDemoDTO.PublicationYear::count).sum())
                .isEqualTo(13);
        assertThat(data.publicationsByQuartile().stream().mapToLong(DirectorDemoDTO.QuartileCount::count).sum())
                .isEqualTo(13);
        assertThat(data.publicationsByQuartile().get(0).quartile()).isEqualTo("Q1");
        assertThat(data.productionByDepartment()).allSatisfy(item -> {
            assertThat(item.total()).isEqualTo(item.projects() + item.books() + item.publications()
                    + item.groups() + item.networks());
        });
        assertThat(data.productionByDepartment()).extracting(DirectorDemoDTO.DepartmentProduction::department)
                .contains("Computación", "Mecánica", "Eléctrica", "Seguridad", "Exactas");
    }

    @Test void dashboardAdditionsLeaveExistingProjectsParticipationsRequestsCertificatesAndSnapshotsUnchanged() {
        // Simula tambien un snapshot ya emitido antes de ampliar el fixture.
        long id = grouped.insert(7101, "8111", OffsetDateTime.parse("2026-12-01T10:00:00-05:00"));
        grouped.complete(id, 7101, "SYNTHETIC-PRESERVED", "<html>Snapshot histórico sin cambios</html>", List.of(8111L));
        var before = preservedRows();
        loadDashboard();
        assertThat(preservedRows()).isEqualTo(before);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.PARTICIPACION WHERE id_proyecto BETWEEN 8810 AND 8817
                """, Long.class)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.ACTIVIDAD_PROYECTO WHERE id_proyecto BETWEEN 8810 AND 8817
                """, Long.class)).isZero();
        assertThat(grouped.find(7101, "8111").orElseThrow().html()).isEqualTo("<html>Snapshot histórico sin cambios</html>");
    }

    private List<List<List<String>>> preservedRows() {
        return List.of(
                "SELECT id_proyecto,codigo,nombre,estado,fecha_inicio,fecha_fin,fecha_liquidacion,observacion_estado FROM SIGI4C_OWNER.PROYECTO_INVESTIGACION WHERE id_proyecto IN (8801,8802) ORDER BY id_proyecto",
                "SELECT id_participacion,id_persona,id_proyecto,id_actividad,estado,observacion,fecha_inicio_participacion,fecha_fin_participacion FROM SIGI4C_OWNER.PARTICIPACION ORDER BY id_participacion",
                "SELECT id_participacion,funcion,descripcion FROM SIGI4C_OWNER.PARTICIPACION_FUNCION ORDER BY id_participacion,funcion",
                "SELECT id_actividad,id_proyecto,observacion FROM SIGI4C_OWNER.ACTIVIDAD_PROYECTO ORDER BY id_actividad,id_proyecto",
                "SELECT id_solicitud,id_persona,id_participacion,id_caso,fecha_solicitud,estado,observacion FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO ORDER BY id_solicitud",
                "SELECT id_certificado,id_solicitud,identificador,fecha_emision FROM SIGI4C_OWNER.CERTIFICADO ORDER BY id_certificado",
                "SELECT id_caso,id_persona_solicitante,id_analista,id_asignador,fecha_recepcion,fecha_asignacion,fecha_inicio_atencion,fecha_cierre,estado,asunto,observacion FROM SIGI4C_OWNER.CASO_ADMINISTRATIVO ORDER BY id_caso",
                "SELECT id_revision,id_solicitud,id_analista,fecha_revision,resolucion,motivo FROM SIGI4C_OWNER.REVISION_ADMINISTRATIVA ORDER BY id_revision",
                "SELECT id,owner_id,selection_key,identifier,issued_at,template_version,html_snapshot FROM SIGI4C_OWNER.DEMO_GROUPED_CERTIFICATE ORDER BY id",
                "SELECT certificate_id,owner_id,participation_id,position FROM SIGI4C_OWNER.DEMO_GROUPED_CERTIFICATE_ITEM ORDER BY certificate_id,position"
        ).stream().map(sql -> jdbc.query(sql, (rs, row) -> {
            List<String> values = new ArrayList<>();
            for (int column = 1; column <= rs.getMetaData().getColumnCount(); column++) values.add(rs.getString(column));
            return values;
        })).toList();
    }
}
