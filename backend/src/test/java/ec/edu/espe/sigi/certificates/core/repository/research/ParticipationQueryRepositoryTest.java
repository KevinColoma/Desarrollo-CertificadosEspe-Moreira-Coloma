/**
 * Archivo: ParticipationQueryRepositoryTest.java. Modulo: certificados.
 * Ejercita las proyecciones y el servicio con un motor local y datos sinteticos.
 */
package ec.edu.espe.sigi.certificates.core.repository.research;

import ec.edu.espe.sigi.certificates.config.IdentityPersistenceConfig;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationSummaryResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.Direction;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationSearch.SortField;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationStatus;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.ParticipationAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import javax.sql.DataSource;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(ParticipationQueryRepositoryTest.JpaTestConfig.class)
@ActiveProfiles("research-query-test")
@TestPropertySource(properties = {
        "spring.jpa.database-platform=org.hibernate.dialect.OracleDialect",
        "spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false"
})
class ParticipationQueryRepositoryTest {

    @Autowired
    private ParticipationQueryService service;

    @Autowired
    private ParticipationQueryRepository repository;

    @Autowired
    private List<String> statements;

    @BeforeEach
    void authenticateTeacher() {
        statements.clear();
        authenticate(101, "VIEW_OWN_PARTICIPATIONS");
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldPageDistinctParticipationsWithStableTiesAndNullsLast() {
        var ids = new ArrayList<Long>();
        for (int page = 0; page < 4; page++) {
            statements.clear();
            var result = service.list(search(page, 2, SortField.START_DATE, Direction.DESC));
            assertThat(result.totalElements()).isEqualTo(7);
            assertThat(result.totalPages()).isEqualTo(4);
            ids.addAll(result.items().stream().map(ParticipationSummaryResponseDTO::participationId).toList());
            assertThat(statements).hasSize(3).allMatch(sql -> sql.contains("p.id_persona = ?"));
            assertThat(statements.get(0)).doesNotContain("ACTIVIDAD_PROYECTO", "PARTICIPACION_FUNCION",
                    "activity_description");
        }
        assertThat(ids).containsExactly(16L, 12L, 13L, 14L, 11L, 15L, 17L).doesNotHaveDuplicates();

        statements.clear();
        var beyond = service.list(search(Integer.MAX_VALUE, 100, SortField.START_DATE, Direction.DESC));
        assertThat(beyond.totalElements()).isEqualTo(7);
        assertThat(beyond.items()).isEmpty();
        assertThat(statements).hasSize(2);

        var ascending = service.list(search(0, 20, SortField.START_DATE, Direction.ASC));
        assertThat(ascending.items()).extracting(ParticipationSummaryResponseDTO::participationId)
                .containsExactly(14L, 12L, 13L, 16L, 11L, 15L, 17L);
        var publication = ascending.items().stream().filter(row -> row.participationId() == 13).findFirst().orElseThrow();
        assertThat(publication.functions()).containsExactly("Autor", "Editor, edición");
        assertThat(publication.directProjectStatus()).isNull();
    }

    @Test
    void shouldFilterAllFiveCategoriesAndCombineStatusWithCategory() {
        for (ParticipationCategory category : ParticipationCategory.values()) {
            var result = service.list(new ParticipationSearch(category, null, 0, 1, SortField.PARTICIPATION_ID,
                    Direction.ASC));
            var expected = switch (category) {
                case PROYECTO -> 11L;
                case LIBRO -> 12L;
                case PUBLICACION -> 13L;
                case GRUPO -> 14L;
                case RED -> 15L;
            };
            assertThat(result.items()).singleElement().satisfies(row -> {
                assertThat(row.participationId()).isEqualTo(expected);
                assertThat(row.category()).isEqualTo(category.name());
            });
            assertThat(result.totalElements()).isEqualTo(
                    category == ParticipationCategory.PUBLICACION || category == ParticipationCategory.GRUPO ? 2 : 1);
        }
        var result = service.list(new ParticipationSearch(ParticipationCategory.GRUPO, ParticipationStatus.ABANDONADA,
                0, 20, SortField.NAME, Direction.DESC));
        assertThat(result.items()).extracting(ParticipationSummaryResponseDTO::participationId).containsExactly(14L);
        assertThat(result.totalElements()).isEqualTo(1);

        var byName = service.list(search(0, 20, SortField.NAME, Direction.ASC));
        assertThat(byName.items()).extracting(ParticipationSummaryResponseDTO::name).isSorted();
        assertThat(byName.items().stream().filter(row -> row.name().equals("Grupo")))
                .extracting(ParticipationSummaryResponseDTO::participationId).containsExactly(14L, 16L);
        var byId = service.list(search(0, 20, SortField.PARTICIPATION_ID, Direction.DESC));
        assertThat(byId.items()).extracting(ParticipationSummaryResponseDTO::participationId)
                .containsExactly(17L, 16L, 15L, 14L, 13L, 12L, 11L);
    }

    @Test
    void shouldReadDirectProjectAndTheFourActivitySubtypesPreservingOptionalValuesAndDates() {
        var project = service.detail(11);
        assertThat(statements).hasSize(2);
        assertThat(project.category()).isEqualTo("PROYECTO");
        assertThat(project.participationStatus()).isEqualTo("ANULADA");
        assertThat(project.observation()).isEqualTo("Observación de participación");
        assertThat(project.directProject()).isEqualTo(new DirectProject(51, "A-51", "Proyecto A", "EN_EJECUCION",
                LocalDateTime.parse("2024-08-10T12:30:42"), null, null, "Observación de estado"));
        assertThat(project.activity()).isNull();
        assertThat(project.relatedProjects()).isEmpty();

        var book = service.detail(12);
        assertThat(book.directProject()).isNull();
        assertThat(book.activity().categoryDetails()).isEqualTo(new BookDetails(71, null, null, null, null, null));
        assertThat(book.relatedProjects()).isEmpty();
        assertThat(book.functions()).isEmpty();

        statements.clear();
        var publication = service.detail(13);
        assertThat(statements).hasSize(3).allMatch(sql -> sql.contains("p.id_persona = ?"));
        assertThat(publication.activity().description()).isEqualTo("Descripción íntegra");
        assertThat(publication.activity().categoryDetails()).isEqualTo(new PublicationDetails(72, null, "Revista",
                LocalDateTime.parse("2024-09-18T21:09:08"), new BigDecimal("123.4567"), "Q2", 3_000_000_001L,
                "1234-5678"));
        assertThat(publication.functions()).containsExactly(
                new Function("Autor", "Nombre de función registrado"), new Function("Editor, edición", null));
        assertThat(publication.relatedProjects()).containsExactly(
                new RelatedProject(51, "A-51", "Proyecto A", "EN_EJECUCION", "Vínculo A"),
                new RelatedProject(52, null, "Proyecto B", "DADO_DE_BAJA", null));

        var group = service.detail(14);
        var laterGroup = service.detail(16);
        assertThat(group.activity().categoryDetails()).isEqualTo(new GroupDetails(73, "G1", "Estado de grupo"));
        assertThat(group.activity()).isEqualTo(laterGroup.activity());
        assertThat(group.startDate()).isEqualTo(LocalDateTime.parse("2025-01-09T08:17:32"));
        assertThat(group.endDate()).isEqualTo(LocalDateTime.parse("2025-01-09T12:34:56"));
        assertThat(laterGroup.startDate()).isEqualTo(LocalDateTime.parse("2025-01-10T08:17:32"));
        assertThat(service.detail(15).activity().categoryDetails()).isEqualTo(new NetworkDetails(74, "Nacional", null));

        var activityWithoutExpectedSubtype = service.detail(17).activity();
        assertThat(activityWithoutExpectedSubtype.activityId()).isEqualTo(65);
        assertThat(activityWithoutExpectedSubtype.categoryDetails()).isNull();
    }

    @Test
    void shouldScopeEveryLookupAndReturnEmptyForAnotherOwnerOrAnUnknownId() {
        assertThatThrownBy(() -> service.detail(90)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Participación no encontrada.");
        assertThatThrownBy(() -> service.detail(99)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Participación no encontrada.");
        assertThat(statements).hasSize(2);
        assertThat(repository.findFunctions(101, List.of(90L))).isEmpty();
        assertThat(repository.findRelatedProjects(101, 90)).isEmpty();

        authenticate(202, "VIEW_OWN_PARTICIPATIONS");
        assertThat(service.detail(90).functions()).extracting(Function::name).containsExactly("Función ajena");
        authenticate(303, "VIEW_OWN_PARTICIPATIONS");
        var empty = service.list(search(0, 20, SortField.START_DATE, Direction.DESC));
        assertThat(empty.items()).isEmpty();
        assertThat(empty.totalElements()).isZero();
    }

    @Test
    void shouldRequireThePermissionEvenWhenTheServiceIsCalledWithoutAController() {
        authenticate(101, "VIEW_OWN_CONTEXT");
        assertThatThrownBy(() -> service.detail(11)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.list(search(0, 20, SortField.START_DATE, Direction.DESC)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(statements).isEmpty();
    }

    private static ParticipationSearch search(int page, int size, SortField sort, Direction direction) {
        return new ParticipationSearch(null, null, page, size, sort, direction);
    }

    private static void authenticate(long personId, String permission) {
        var principal = new MockPrincipal("fixture", personId, "Fixture", List.of("DOCENTE"));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority(permission))));
        SecurityContextHolder.setContext(context);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Profile("research-query-test")
    @ImportAutoConfiguration({HibernateJpaAutoConfiguration.class, TransactionAutoConfiguration.class})
    @Import({IdentityPersistenceConfig.class, ParticipationRowMapper.class, ParticipationAccess.class,
            ParticipationQueryService.class})
    static class JpaTestConfig {

        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:participation_queries;MODE=Oracle", "sa", "");
        }

        @Bean
        List<String> statements() {
            return new ArrayList<>();
        }

        @Bean
        HibernatePropertiesCustomizer fixtureQueries(List<String> statements) throws IOException {
            String fixture = new ClassPathResource("research/participation-fixture.sql")
                    .getContentAsString(StandardCharsets.UTF_8);
            return properties -> properties.put("hibernate.session_factory.statement_inspector",
                    (org.hibernate.resource.jdbc.spi.StatementInspector) sql -> {
                        assertThat(sql).startsWith("SELECT ").contains("TESIS_ESPE.PARTICIPACION");
                        statements.add(sql);
                        // El CTE simula las tablas con SELECT; no se crea ni se puebla un esquema.
                        return fixture + "\n" + sql.replace("TESIS_ESPE.", "");
                    });
        }
    }
}
