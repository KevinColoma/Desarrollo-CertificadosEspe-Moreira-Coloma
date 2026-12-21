/**
 * Archivo: Sigi4cAdministrativeFixtureTest.java. Modulo: certificados.
 * Relaciones y dominios V2 en una H2 propia; no implementa operaciones administrativas.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

class Sigi4cAdministrativeFixtureTest {
    private Sigi4cHttpStore store;
    private JdbcTemplate jdbc;
    @BeforeEach void open() throws Exception { store = new Sigi4cHttpStore(); jdbc = new JdbcTemplate(store.owner); }
    @AfterEach void close() { store.close(); }

    @Test void initializesTheExistingExternalReferenceAndPreservesInternalScenarios() {
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s
                JOIN SIGI4C_OWNER.CASO_ADMINISTRATIVO c ON c.id_caso=s.id_caso
                  AND c.id_persona_solicitante=s.id_persona
                WHERE s.id_solicitud=9103 AND s.id_persona=7101 AND s.id_participacion=8103 AND c.id_caso=9601
                """, Long.class)).isEqualTo(1);
        assertThat(count("SOLICITUD_CERTIFICADO")).isEqualTo(4);
        assertThat(count("CERTIFICADO")).isEqualTo(1);
        assertThat(count("CASO_ADMINISTRATIVO")).isEqualTo(1);
        assertThat(count("REVISION_ADMINISTRATIVA")).isZero();
        assertThat(store.countPair(7101, 8104)).isZero();
        assertThat(store.countPair(7101, 8105)).isZero();
    }

    @Test void preparesAnExternalPersonWithThreeUnusedParticipationsAndNoRoles() {
        assertThat(jdbc.queryForList("""
                SELECT p.id_participacion FROM SIGI4C_OWNER.PARTICIPACION p
                WHERE p.id_persona=7701 AND NOT EXISTS (
                  SELECT 1 FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO s WHERE s.id_participacion=p.id_participacion)
                ORDER BY p.id_participacion
                """, Long.class)).containsExactly(8301L, 8302L, 8303L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.PERSONA_ROL WHERE id_persona=7701", Long.class)).isZero();
    }

    @ParameterizedTest @ValueSource(strings = {"RECIBIDO", "ASIGNADO", "EN_REVISION", "CERRADO"})
    void acceptsOnlyTheDocumentedCaseStateDomain(String state) {
        jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET estado=? WHERE id_caso=9601", state);
        // Solo dominio de datos: no prueba transiciones, asignacion o cierre de negocio.
    }

    @ParameterizedTest @ValueSource(strings = {"REGISTRADA", "EN_REVISION", "OBSERVADA", "APROBADA",
            "DENEGADA", "EMITIDA", "CERRADA_SIN_EMISION"})
    void acceptsTheSevenV2RequestStatesWithoutDefiningAWorkflow(String state) {
        jdbc.update("UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado=? WHERE id_solicitud=9103", state);
    }

    @ParameterizedTest @ValueSource(strings = {"EMITIR", "OBSERVAR", "NO_EMITIR"})
    void supportsSeveralReviewRowsForOneRequest(String resolution) {
        review(9103, 7303, "OBSERVAR", "Primera decision");
        review(9103, 7603, resolution, "Otra decision de prueba");
        assertThat(jdbc.queryForList("SELECT motivo FROM SIGI4C_OWNER.REVISION_ADMINISTRATIVA ORDER BY id_revision",
                String.class)).containsExactly("Primera decision", "Otra decision de prueba");
    }

    @Test void rejectsUnknownStatesAndResolutions() {
        assertThatThrownBy(() -> jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET estado='OTRO'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE SIGI4C_OWNER.SOLICITUD_CERTIFICADO SET estado='NO_EMITIR'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> review(9103, 7603, "DENEGADA", "No es resolucion"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test void enforcesCaseAndParticipationOwnershipAndGlobalRequestUniqueness() {
        newCase(12000, 7701);
        newCase(12001, 7701);
        assertThatThrownBy(() -> request(10000, 7701, 8301, 9601))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> request(10000, 7701, 8104, 12000))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> request(10000, 7701, 8301, 99999))
                .isInstanceOf(DataIntegrityViolationException.class);
        request(10000, 7701, 8301, 12000);
        request(10001, 7701, 8302, 12000);
        request(10002, 7701, 8303, 12000);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER.SOLICITUD_CERTIFICADO WHERE id_caso=12000",
                Long.class)).isEqualTo(3);
        assertThatThrownBy(() -> request(10003, 7701, 8301, 12001))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test void enforcesActorAndReviewForeignKeysWithoutEquatingThemWithPermissions() {
        assertThatThrownBy(() -> newCase(12000, 99999)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET id_analista=99999"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE SIGI4C_OWNER.CASO_ADMINISTRATIVO SET id_asignador=99999"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> review(99999, 7603, "OBSERVAR", "Referencia invalida"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> review(9103, 99999, "OBSERVAR", "Actor inexistente"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM SIGI4C_OWNER." + table, Long.class); }
    private void newCase(long id, long person) {
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.CASO_ADMINISTRATIVO
                (id_caso,id_persona_solicitante,fecha_recepcion,estado)
                VALUES (?,?,TIMESTAMP '2026-01-03 10:00:00','RECIBIDO')
                """, id, person);
    }
    private void request(long id, long person, long participation, long caseId) {
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.SOLICITUD_CERTIFICADO
                (id_solicitud,id_persona,id_participacion,id_caso,fecha_solicitud,estado)
                VALUES (?,?,?,?,TIMESTAMP '2026-01-03 10:00:00','REGISTRADA')
                """, id, person, participation, caseId);
    }
    private void review(long request, long analyst, String resolution, String reason) {
        jdbc.update("""
                INSERT INTO SIGI4C_OWNER.REVISION_ADMINISTRATIVA
                (id_solicitud,id_analista,fecha_revision,resolucion,motivo)
                VALUES (?,?,TIMESTAMP '2026-01-04 10:00:00',?,?)
                """, request, analyst, resolution, reason);
    }
}
