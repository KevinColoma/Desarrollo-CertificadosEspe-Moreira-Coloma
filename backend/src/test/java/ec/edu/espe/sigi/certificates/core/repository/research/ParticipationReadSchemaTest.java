package ec.edu.espe.sigi.certificates.core.repository.research;

import ec.edu.espe.sigi.certificates.core.mapper.research.ParticipationRowMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ParticipationReadSchemaTest {

    @Test
    void historicalSelectionLeavesTheSqlUnchanged() {
        String sql = "SELECT p.id_persona FROM TESIS_ESPE.PARTICIPACION p WHERE p.id_persona = :ownerId";
        assertThat(ParticipationReadSchema.HISTORICAL.qualify(sql)).isSameAs(sql);
    }

    @Test
    void closedSigi4cSelectionChangesOnlyObjectQualification() {
        String sql = """
                SELECT p.id_participacion, a.nombre FROM TESIS_ESPE.PARTICIPACION p
                LEFT JOIN TESIS_ESPE.ACTIVIDAD_CERTIFICABLE a ON p.id_actividad = a.id_actividad
                WHERE p.id_persona = :ownerId ORDER BY p.id_participacion
                """;
        assertThat(ParticipationReadSchema.values()).containsExactly(
                ParticipationReadSchema.HISTORICAL, ParticipationReadSchema.SIGI4C);
        assertThat(ParticipationReadSchema.SIGI4C.qualify(sql)).isEqualTo("""
                SELECT p.id_participacion, a.nombre FROM SIGI4C_OWNER.PARTICIPACION p
                LEFT JOIN SIGI4C_OWNER.ACTIVIDAD_CERTIFICABLE a ON p.id_actividad = a.id_actividad
                WHERE p.id_persona = :ownerId ORDER BY p.id_participacion
                """);
    }

    @Test
    void missingSelectionCannotFallBackImplicitlyToHistoricalObjects() {
        assertThatThrownBy(() -> new ParticipationReadQueriesImpl(
                mock(EntityManager.class), new ParticipationRowMapper(), null))
                .isInstanceOf(NullPointerException.class).hasMessage("schema");
    }
}
