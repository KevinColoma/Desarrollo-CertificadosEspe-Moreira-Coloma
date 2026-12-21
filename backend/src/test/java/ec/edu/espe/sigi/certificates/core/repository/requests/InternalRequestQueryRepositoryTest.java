/**
 * Archivo: InternalRequestQueryRepositoryTest.java. Modulo: certificados.
 * Verifica SQL, proyeccion y titularidad con un fixture de solo lectura en H2.
 */
package ec.edu.espe.sigi.certificates.core.repository.requests;

import ec.edu.espe.sigi.certificates.config.IdentityPersistenceConfig;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.requests.InternalRequestMapperImpl;
import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import ec.edu.espe.sigi.certificates.core.model.requests.InternalRequestSearch;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.hibernate.resource.jdbc.spi.StatementInspector;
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
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(InternalRequestQueryRepositoryTest.JpaTestConfig.class)
@ActiveProfiles("internal-request-query-test")
@TestPropertySource(properties = {
        "spring.jpa.database-platform=org.hibernate.dialect.OracleDialect",
        "spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false",
        "spring.jackson.time-zone=America/Guayaquil"
})
class InternalRequestQueryRepositoryTest {

    private static final String INTERNAL_PERMISSION = "VIEW_OWN_INTERNAL_REQUESTS";
    private static final InternalRequestSearch DEFAULT_SEARCH = new InternalRequestSearch(null, 0, 20);

    @Autowired
    private InternalRequestQueryService service;

    @Autowired
    private List<String> statements;

    @BeforeEach
    void setUp() {
        statements.clear();
        authenticate(101, INTERNAL_PERMISSION);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldPageInternalRowsByDateAndDescendingIdWithoutChangingHistoricalStates() {
        var rows = new ArrayList<InternalRequestResponseDTO>();
        for (int page = 0; page < 3; page++) {
            var result = service.list(new InternalRequestSearch(null, page, 3));
            assertThat(result.page()).isEqualTo(page);
            assertThat(result.totalElements()).isEqualTo(7);
            assertThat(result.totalPages()).isEqualTo(3);
            rows.addAll(result.items());
        }
        assertThat(rows).extracting(InternalRequestResponseDTO::requestId)
                .containsExactly(82L, 81L, 83L, 84L, 85L, 86L, 87L);
        assertThat(rows).extracting(InternalRequestResponseDTO::status)
                .containsExactly("REGISTRADA", "EMITIDA", "OBSERVADA", "DENEGADA",
                        "CERRADA_SIN_EMISION", "APROBADA", "EN_REVISION");
        assertThat(statements).hasSize(6);
        assertThat(statements.get(1)).contains("COUNT(*)").doesNotContain("LEFT JOIN");

        var beyond = service.list(new InternalRequestSearch(null, Integer.MAX_VALUE, 100));
        assertThat(beyond.items()).isEmpty();
        assertThat(beyond.totalElements()).isEqualTo(7);
    }

    @Test
    void shouldFilterPageAndCountByTheSameParticipationAndReturnEmptyForOtherScopes() {
        var result = service.list(new InternalRequestSearch(11L, 0, 20));
        assertThat(result.items()).extracting(InternalRequestResponseDTO::requestId).containsExactly(81L);
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(statements).hasSize(2).allMatch(sql -> sql.contains("s.id_participacion = ?"));

        for (long participationId : List.of(18L, 90L, 99L)) {
            var empty = service.list(new InternalRequestSearch(participationId, 0, 20));
            assertThat(empty.items()).isEmpty();
            assertThat(empty.totalElements()).isZero();
            assertThat(empty.totalPages()).isZero();
        }
        authenticate(303, INTERNAL_PERMISSION);
        var empty = service.list(DEFAULT_SEARCH);
        assertThat(empty.items()).isEmpty();
        assertThat(empty.totalElements()).isZero();
    }

    @Test
    void shouldFilterIssuedBeforePaginationAndKeepCountOwnerAndParticipationScope() {
        var issued = service.list(new InternalRequestSearch(null, 0, 1, true));
        assertThat(issued.items()).extracting(InternalRequestResponseDTO::requestId).containsExactly(81L);
        assertThat(issued.totalElements()).isEqualTo(1);
        assertThat(issued.totalPages()).isEqualTo(1);
        assertThat(statements).hasSize(2).allMatch(sql -> sql.contains("s.estado = 'EMITIDA'"));
        assertThat(service.list(new InternalRequestSearch(null, 1, 1, true)).items()).isEmpty();
        assertThat(service.list(new InternalRequestSearch(11L, 0, 1, true)).totalElements()).isEqualTo(1);
        assertThat(service.list(new InternalRequestSearch(12L, 0, 1, true)).totalElements()).isZero();
        authenticate(202, INTERNAL_PERMISSION);
        assertThat(service.list(new InternalRequestSearch(null, 0, 20, true)).items())
                .extracting(InternalRequestResponseDTO::requestId).containsExactly(89L);
    }

    @Test
    void shouldReadOnlyOwnInternalDetailAndPreserveOptionalMetadataAndTimestamps() {
        var request = service.detail(81);
        assertThat(request.requestedAt()).isEqualTo(OffsetDateTime.parse("2025-02-11T10:00:00.123456-05:00"));
        assertThat(request.certificate()).isEqualTo(new InternalRequestResponseDTO.CertificateSummary(91,
                "SYNTHETIC-91", OffsetDateTime.parse("2025-02-11T12:30:00.456789-05:00")));
        assertThat(service.detail(82).certificate()).isNull();

        for (long requestId : List.of(88L, 89L, 99L)) {
            assertThatThrownBy(() -> service.detail(requestId)).isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Solicitud no encontrada.");
        }
        assertThat(statements).hasSize(5).allMatch(sql -> sql.contains("s.id_solicitud = ?"));

        authenticate(202, INTERNAL_PERMISSION);
        assertThat(service.detail(89).certificate().identifier()).isEqualTo("SYNTHETIC-OTHER-OWNER");
        assertThat(service.list(DEFAULT_SEARCH).items()).extracting(InternalRequestResponseDTO::requestId)
                .containsExactly(89L);
    }

    @Test
    void shouldRejectPortfolioPermissionAloneBeforeQuerying() {
        authenticate(101, "VIEW_OWN_PARTICIPATIONS");
        assertThatThrownBy(() -> service.list(DEFAULT_SEARCH)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.detail(81)).isInstanceOf(AccessDeniedException.class);
        assertThat(statements).isEmpty();
    }

    private static void authenticate(long personId, String permission) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new MockPrincipal("fixture", personId, "Fixture", List.of("DOCENTE")),
                null, List.of(new SimpleGrantedAuthority(permission))));
        SecurityContextHolder.setContext(context);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Profile("internal-request-query-test")
    @ImportAutoConfiguration({HibernateJpaAutoConfiguration.class, TransactionAutoConfiguration.class})
    @Import({IdentityPersistenceConfig.class, ParticipationRowMapper.class, InternalRequestQueryRepository.class,
            InternalRequestMapperImpl.class, InternalRequestQueryService.class, OwnResourceAccess.class})
    static class JpaTestConfig {

        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:internal_request_queries;MODE=Oracle", "sa", "");
        }

        @Bean
        List<String> statements() {
            return new ArrayList<>();
        }

        @Bean
        HibernatePropertiesCustomizer fixtureQueries(List<String> statements) throws IOException {
            String fixture = new ClassPathResource("requests/internal-request-fixture.sql")
                    .getContentAsString(StandardCharsets.UTF_8);
            return properties -> properties.put("hibernate.session_factory.statement_inspector", (StatementInspector) sql -> {
                assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
                assertThat(sql).startsWith("SELECT ").contains("TESIS_ESPE.SOLICITUD_CERTIFICADO",
                                "s.id_persona = ?", "s.id_caso IS NULL")
                        .doesNotContain("DIRECTOR_FIRMANTE", "FIRMA_IMAGEN", "CASO_ADMINISTRATIVO", "OBSERVACION");
                statements.add(sql);
                return fixture + "\n" + sql.replace("TESIS_ESPE.", "");
            });
        }
    }
}
