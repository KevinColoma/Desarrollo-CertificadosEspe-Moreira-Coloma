
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class Sigi4cInternalRequestReadAdapterTest {

    private Sigi4cInternalRequestReadAdapter repository;

    @BeforeEach
    void prepareSyntheticDatabase() {
        String dbName = "read4c_"
                + UUID.randomUUID().toString().replace("-", "");

        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + dbName
                        + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                "sa",
                "");

        var jdbc = new JdbcTemplate(dataSource);

        jdbc.execute("CREATE SCHEMA SIGI4C_OWNER");

        jdbc.execute("""
                CREATE TABLE SIGI4C_OWNER.REQUEST_TEST (
                    id_persona BIGINT,
                    id_participacion BIGINT,
                    id_solicitud BIGINT PRIMARY KEY,
                    estado VARCHAR(40),
                    fecha_solicitud TIMESTAMP,
                    id_certificado BIGINT,
                    identificador VARCHAR(100),
                    fecha_emision TIMESTAMP,
                    id_caso BIGINT
                )
                """);

        jdbc.execute("""
                CREATE VIEW SIGI4C_OWNER.V_RO_SOLICITUD_INTERNA AS
                SELECT id_persona, id_participacion, id_solicitud,
                       estado, fecha_solicitud, id_certificado,
                       identificador, fecha_emision
                FROM SIGI4C_OWNER.REQUEST_TEST
                WHERE id_caso IS NULL
                """);

        jdbc.execute("""
                INSERT INTO SIGI4C_OWNER.REQUEST_TEST
                VALUES (10, 5000, 101, 'REGISTRADA',
                        TIMESTAMP '2026-12-01 10:00:00',
                        NULL, NULL, NULL, NULL)
                """);

        jdbc.execute("""
                INSERT INTO SIGI4C_OWNER.REQUEST_TEST
                VALUES (10, 5001, 102, 'EMITIDA',
                        TIMESTAMP '2026-12-02 10:00:00',
                        900, 'CERT-900',
                        TIMESTAMP '2026-12-02 12:00:00', NULL)
                """);

        jdbc.execute("""
                INSERT INTO SIGI4C_OWNER.REQUEST_TEST
                VALUES (20, 6000, 201, 'REGISTRADA',
                        TIMESTAMP '2026-12-02 11:00:00',
                        NULL, NULL, NULL, NULL)
                """);

        jdbc.execute("""
                INSERT INTO SIGI4C_OWNER.REQUEST_TEST
                VALUES (10, 5002, 103, 'REGISTRADA',
                        TIMESTAMP '2026-12-02 13:00:00',
                        NULL, NULL, NULL, 1)
                """);

        repository = new Sigi4cInternalRequestReadAdapter(dataSource);
    }

    @Test
    void returnsOnlyOwnersInternalRequests() {
        var page = repository.findPage(10, null, 0, 20);

        assertThat(page)
                .extracting(row -> row.requestId())
                .containsExactly(102L, 101L);

        assertThat(repository.count(10, null)).isEqualTo(2);
        assertThat(repository.count(20, null)).isEqualTo(1);
    }

    @Test
    void filtersByParticipationAndSupportsPagination() {
        assertThat(repository.count(10, 5001L)).isEqualTo(1);

        assertThat(repository.findPage(10, 5001L, 0, 20))
                .extracting(row -> row.requestId())
                .containsExactly(102L);

        assertThat(repository.findPage(10, null, 1, 1))
                .extracting(row -> row.requestId())
                .containsExactly(101L);
    }

    @Test
    void filtersIssuedRowsInPageAndCountWithoutChangingTheUnfilteredContract() {
        assertThat(repository.findPage(10, null, 0, 1, true))
                .extracting(row -> row.requestId()).containsExactly(102L);
        assertThat(repository.count(10, null, true)).isEqualTo(1);
        assertThat(repository.findPage(10, null, 1, 1, true)).isEmpty();
        assertThat(repository.count(10, 5000L, true)).isZero();
        assertThat(repository.findPage(10, 5000L, 0, 20, true)).isEmpty();
        assertThat(repository.count(20, null, true)).isZero();
        assertThat(repository.count(10, null)).isEqualTo(2);
    }

    @Test
    void protectsDetailsByOwner() {
        assertThat(repository.findDetail(10, 201)).isEmpty();
        assertThat(repository.findDetail(10, 103)).isEmpty();
        assertThat(repository.findDetail(10, 101)).isPresent();
    }

    @Test
    void mapsOptionalCertificate() {
        var withoutCertificate =
                repository.findDetail(10, 101).orElseThrow();

        var withCertificate =
                repository.findDetail(10, 102).orElseThrow();

        assertThat(withoutCertificate.certificate()).isNull();

        assertThat(withCertificate.certificate()).isNotNull();
        assertThat(withCertificate.certificate().certificateId())
                .isEqualTo(900L);
        assertThat(withCertificate.certificate().identifier())
                .isEqualTo("CERT-900");
    }

    @Test
    void rejectsInvalidIdentifiersAndPagination() {
        assertThatThrownBy(() -> repository.count(0, null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(
                () -> repository.findPage(10, null, -1, 20))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(
                () -> repository.findPage(10, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
