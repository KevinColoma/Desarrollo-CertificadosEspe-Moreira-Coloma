/**
 * Archivo: CertificateHistoricalReadAssemblerTest.java. Modulo: certificados.
 * Vectores en memoria basados en el fixture H2 y en el firmante INACTIVO del fixture 4C.
 * Las variantes de categoria/FK son solo pruebas: no ejecutan SQL ni emiten registros.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO.CertificateSummary;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapperImpl;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateHistoricalReadData;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateHistoricalReadData.*;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.security.MockPrincipal;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.*;
import static org.assertj.core.api.Assertions.*;

class CertificateHistoricalReadAssemblerTest {
    private final CertificateHistoricalReadAssembler assembler = new CertificateHistoricalReadAssembler(
            new OwnResourceAccess(), new CertificateDocumentMapperImpl());
    private static final OffsetDateTime REQUESTED = OffsetDateTime.parse("2026-01-02T10:00:00.123456-05:00");
    private static final OffsetDateTime ISSUED = OffsetDateTime.parse("2026-01-03T12:00:00-05:00");
    private static final Person RECIPIENT = new Person(7101, "Docente", "Uno");
    private static final Person SIGNER_PERSON = new Person(7202, "Docente", "Dos");
    // El fixture H2 no tiene director/FK: estas dos claves son solo del vector unitario.
    private static final long HISTORICAL_SIGNER = 9701;
    private static final long OTHER_ACTIVE_SIGNER = 9702;

    @BeforeEach void authorize() {
        authenticate(VIEW_OWN_INTERNAL_REQUESTS.name(), VIEW_OWN_PARTICIPATIONS.name());
    }
    @AfterEach void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test void preservesTheExactInactiveSignerReferenceAndEmissionMetadata() {
        var source = source(ParticipationCategory.PROYECTO);
        var facts = assembler.assemble(source);
        assertThat(facts.referencedSigner()).isSameAs(source.signer());
        assertThat(facts.referencedSigner().signerId()).isEqualTo(HISTORICAL_SIGNER);
        assertThat(facts.referencedSigner().status()).isEqualTo("INACTIVO");
        assertThat(facts.certificate().identifier()).isEqualTo("SYNTHETIC-6A-CERT");
        assertThat(facts.certificate().requestedAt()).isEqualTo(REQUESTED);
        assertThat(facts.certificate().issuedAt()).isEqualTo(ISSUED);
        assertThat(facts.currentRecipient()).isEqualTo(RECIPIENT);
    }

    @Test void rejectsAnActiveSignerThatDoesNotMatchTheCertificatesForeignKey() {
        var source = source(ParticipationCategory.PROYECTO);
        var active = new Signer(OTHER_ACTIVE_SIGNER, SIGNER_PERSON, "Firmante ficticio", "image/png",
                LocalDateTime.of(2026, 1, 1, 0, 0), null, LocalDateTime.of(2026, 1, 1, 10, 0), "ACTIVO");
        assertIncomplete(replace(source, source.request(), source.certificateRequestId(),
                source.certificateSignerId(), source.recipient(), source.participation(), active));
    }

    @Test void alsoAcceptsAnActiveVersionOnlyWhenItIsTheReferencedOne() {
        var d = source(ParticipationCategory.PROYECTO);
        var active = new Signer(HISTORICAL_SIGNER, SIGNER_PERSON, "Firmante ficticio", "image/png",
                LocalDateTime.of(2025, 1, 1, 0, 0), null, LocalDateTime.of(2025, 1, 1, 10, 0), "ACTIVO");
        assertThat(assembler.assemble(replace(d, d.request(), 9101L, HISTORICAL_SIGNER,
                d.recipient(), d.participation(), active)).referencedSigner()).isEqualTo(active);
    }

    @ParameterizedTest
    @EnumSource(ParticipationCategory.class)
    void preservesAllFiveCategoriesWithoutInventingMandatoryRelatedProjects(ParticipationCategory category) {
        var facts = assembler.assemble(source(category));
        assertThat(facts.currentParticipation().category()).isEqualTo(category.name());
        assertThat(facts.currentParticipation().relatedProjects()).isEmpty();
        assertThat(facts.currentParticipation().directProject() != null)
                .isEqualTo(category == ParticipationCategory.PROYECTO);
        assertThat(facts.currentParticipation().activity() != null)
                .isEqualTo(category != ParticipationCategory.PROYECTO);
    }

    @Test void retainsZeroOrManyActivityProjectsAndDoesNotRequireSettlement() {
        var source = source(ParticipationCategory.PUBLICACION);
        var detail = source.participation().detail();
        var links = new ArrayList<>(List.of(
                new RelatedProject(8801, "SYNTHETIC-PROJECT", "Proyecto integral", "EN_EJECUCION", null),
                new RelatedProject(8802, null, "Proyecto de prueba adicional", "CREADO", null)));
        var enriched = detail(detail, detail.participationId(), detail.category(), detail.directProject(), detail.activity(), links);
        var facts = assembler.assemble(withParticipation(source,
                new Participation(7101, null, 8902L, enriched)));
        links.clear();
        assertThat(facts.currentParticipation().relatedProjects()).hasSize(2);
        assertThat(facts.currentParticipation().relatedProjects().get(0).status()).isEqualTo("EN_EJECUCION");
        assertThatThrownBy(() -> facts.currentParticipation().relatedProjects().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void leavesNullablePeriodsAndCategoryAttributesAbsentRatherThanInventingValues() {
        var facts = assembler.assemble(source(ParticipationCategory.LIBRO));
        assertThat(facts.currentParticipation().startDate()).isNull();
        assertThat(facts.currentParticipation().endDate()).isNull();
        var book = (BookDetails) facts.currentParticipation().activity().categoryDetails();
        assertThat(book.isbn()).isNull();
        assertThat(book.publisher()).isNull();
        assertThat(facts.missingInstitutionalEvidence()).containsExactlyInAnyOrder(MissingEvidence.values());
    }

    @Test void returnsNoSignatureBytesOrHistoricalTemplateAndCannotClaimOriginalEquivalence() {
        var facts = assembler.assemble(source(ParticipationCategory.PROYECTO));
        assertThat(facts.missingInstitutionalEvidence()).contains(
                MissingEvidence.HISTORICAL_TEMPLATE_BINDING,
                MissingEvidence.EMISSION_DATA_SNAPSHOT_OR_EQUIVALENT_EVIDENCE,
                MissingEvidence.AUTHORIZED_HISTORICAL_SIGNATURE, MissingEvidence.APPROVED_CONTENT);
        assertThat(Arrays.stream(Signer.class.getRecordComponents()).map(c -> c.getType().getName()))
                .doesNotContain("[B", "java.sql.Blob", "java.io.InputStream");
    }

    @Test void doesNotTruncateTheTimeThatOracleDateCanStoreInSignerValidity() {
        var d = source(ParticipationCategory.PROYECTO);
        var start = LocalDateTime.parse("2025-01-01T10:15:30");
        var end = LocalDateTime.parse("2025-12-31T17:45:15");
        var signer = new Signer(HISTORICAL_SIGNER, SIGNER_PERSON, "Firmante ficticio", "image/png",
                start, end, d.signer().registeredAt(), "INACTIVO");
        var facts = assembler.assemble(replace(d, d.request(), 9101L, HISTORICAL_SIGNER,
                d.recipient(), d.participation(), signer));
        assertThat(facts.referencedSigner().validFrom()).isEqualTo(start);
        assertThat(facts.referencedSigner().validUntil()).isEqualTo(end);
    }

    @ParameterizedTest
    @ValueSource(strings = {"foreign", "external", "absent"})
    void hidesForeignExternalAndMissingRequestsWithTheSameNotFound(String scope) {
        var d = source(ParticipationCategory.PROYECTO);
        var supplied = scope.equals("absent") ? null : new CertificateHistoricalReadData(d.request(),
                scope.equals("foreign") ? 7202 : 7101, scope.equals("external") ? 9601L : null,
                d.certificateRequestId(), d.certificateSignerId(), d.recipient(), d.participation(), d.signer());
        assertThatThrownBy(() -> assembler.assemble(supplied)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Solicitud no encontrada.");
    }

    @Test void authorizesBeforeInspectingEvenMissingData() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> assembler.assemble(null)).isInstanceOf(AccessDeniedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"VIEW_OWN_INTERNAL_REQUESTS", "VIEW_OWN_PARTICIPATIONS"})
    void requiresBothExistingReadCapabilitiesRatherThanInferringThemFromADisplayRole(String onlyPermission) {
        authenticate(onlyPermission);
        assertThatThrownBy(() -> assembler.assemble(source(ParticipationCategory.PROYECTO)))
                .isInstanceOf(AccessDeniedException.class);
    }

    enum Defect {
        NOT_ISSUED, NO_CERTIFICATE, NO_REQUEST_DATE, NO_EMISSION_DATE,
        NO_CERTIFICATE_REQUEST_FK, WRONG_CERTIFICATE_REQUEST_FK, NO_SIGNER_FK, NO_SIGNER_RECORD,
        NO_SIGNER_PERSON, NO_SIGNER_POSITION, NO_RECIPIENT, WRONG_RECIPIENT, NO_PARTICIPATION,
        WRONG_PARTICIPATION_OWNER, WRONG_PARTICIPATION_ID, BOTH_TARGETS, WRONG_PROJECT_FK,
        NO_FUNCTIONS_READ, NO_PROJECTS_READ, MISSING_CATEGORY_DETAILS, WRONG_CATEGORY_DETAILS, UNKNOWN_CATEGORY
    }

    @ParameterizedTest
    @EnumSource(Defect.class)
    void rejectsIncompleteOrInconsistentFactsWithoutSubstitutingValues(Defect defect) {
        var d = source(ParticipationCategory.PROYECTO);
        var p = d.participation();
        var detail = p.detail();
        var r = d.request();
        CertificateHistoricalReadData broken = switch (defect) {
            case NOT_ISSUED -> withRequest(d, new InternalRequestResponseDTO(9101, 8101, "REGISTRADA", REQUESTED, r.certificate()));
            case NO_CERTIFICATE -> withRequest(d, new InternalRequestResponseDTO(9101, 8101, "EMITIDA", REQUESTED, null));
            case NO_REQUEST_DATE -> withRequest(d, new InternalRequestResponseDTO(9101, 8101, "EMITIDA", null, r.certificate()));
            case NO_EMISSION_DATE -> withRequest(d, new InternalRequestResponseDTO(9101, 8101, "EMITIDA", REQUESTED,
                    new CertificateSummary(9501, "SYNTHETIC-6A-CERT", null)));
            case NO_CERTIFICATE_REQUEST_FK -> replace(d, r, null, d.certificateSignerId(), d.recipient(), p, d.signer());
            case WRONG_CERTIFICATE_REQUEST_FK -> replace(d, r, 9102L, d.certificateSignerId(), d.recipient(), p, d.signer());
            case NO_SIGNER_FK -> replace(d, r, 9101L, null, d.recipient(), p, d.signer());
            case NO_SIGNER_RECORD -> replace(d, r, 9101L, d.certificateSignerId(), d.recipient(), p, null);
            case NO_SIGNER_PERSON -> replace(d, r, 9101L, d.certificateSignerId(), d.recipient(), p,
                    new Signer(HISTORICAL_SIGNER, null, "Firmante ficticio", "image/png",
                            d.signer().validFrom(), d.signer().validUntil(), d.signer().registeredAt(), "INACTIVO"));
            case NO_SIGNER_POSITION -> replace(d, r, 9101L, d.certificateSignerId(), d.recipient(), p,
                    new Signer(HISTORICAL_SIGNER, SIGNER_PERSON, null, "image/png",
                            d.signer().validFrom(), d.signer().validUntil(), d.signer().registeredAt(), "INACTIVO"));
            case NO_RECIPIENT -> replace(d, r, 9101L, d.certificateSignerId(), null, p, d.signer());
            case WRONG_RECIPIENT -> replace(d, r, 9101L, d.certificateSignerId(), SIGNER_PERSON, p, d.signer());
            case NO_PARTICIPATION -> withParticipation(d, null);
            case WRONG_PARTICIPATION_OWNER -> withParticipation(d, new Participation(7202, 8801L, null, detail));
            case WRONG_PARTICIPATION_ID -> withParticipation(d, new Participation(7101, 8801L, null,
                    detail(detail, 8102, "PROYECTO", detail.directProject(), null, List.of())));
            case BOTH_TARGETS -> withParticipation(d, new Participation(7101, 8801L, 8901L, detail));
            case WRONG_PROJECT_FK -> withParticipation(d, new Participation(7101, 8802L, null, detail));
            case NO_FUNCTIONS_READ -> withParticipation(d, new Participation(7101, 8801L, null,
                    new ParticipationDetailResponseDTO(8101, "PROYECTO", "Proyecto integral", "REGISTRADA",
                            null, null, null, null, detail.directProject(), null, List.of())));
            case NO_PROJECTS_READ -> withParticipation(d, new Participation(7101, 8801L, null,
                    detail(detail, 8101, "PROYECTO", detail.directProject(), null, null)));
            case MISSING_CATEGORY_DETAILS, WRONG_CATEGORY_DETAILS -> {
                var activity = source(ParticipationCategory.LIBRO);
                yield withParticipation(activity, new Participation(7101, null, 8901L,
                        detail(activity.participation().detail(), 8102, "LIBRO", null,
                                new Activity(8901, "Libro integral sin proyecto", null,
                                        defect == Defect.MISSING_CATEGORY_DETAILS ? null
                                                : new GroupDetails(9003, null, null)), List.of())));
            }
            case UNKNOWN_CATEGORY -> withParticipation(d, new Participation(7101, 8801L, null,
                    detail(detail, 8101, "OTRA", detail.directProject(), null, List.of())));
        };
        assertIncomplete(broken);
        // Los DTO/records suministrados no se modifican al rechazar otro vector.
        assertThat(d.request().status()).isEqualTo("EMITIDA");
        assertThat(d.signer().status()).isEqualTo("INACTIVO");
    }

    private void assertIncomplete(CertificateHistoricalReadData data) {
        assertThatThrownBy(() -> assembler.assemble(data)).isInstanceOf(IllegalStateException.class)
                .hasMessage("Incomplete or inconsistent historical certificate data.");
    }

    private static void authenticate(String... permissions) {
        var principal = new MockPrincipal("fixture-one", 7101, "Etiqueta no certificante", List.of("DOCENTE"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null,
                Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList()));
    }

    private static CertificateHistoricalReadData source(ParticipationCategory category) {
        boolean project = category == ParticipationCategory.PROYECTO;
        long partId = switch (category) {
            case PROYECTO -> 8101; case LIBRO -> 8102; case PUBLICACION -> 8108; case GRUPO -> 8109; case RED -> 8110;
        };
        long activityId = switch (category) {
            case LIBRO -> 8901; case PUBLICACION -> 8902; case GRUPO -> 8903; case RED -> 8904; default -> 0;
        };
        CategoryDetails specifics = switch (category) {
            case LIBRO -> new BookDetails(9001, null, null, null, null, null);
            case PUBLICACION -> new PublicationDetails(9002, null, null, null, null, null, null, null);
            case GRUPO -> new GroupDetails(9003, null, null);
            case RED -> new NetworkDetails(9004, null, null);
            default -> null;
        };
        String name = switch (category) {
            case PROYECTO -> "Proyecto integral"; case LIBRO -> "Libro integral sin proyecto";
            case PUBLICACION -> "Publicacion integral"; case GRUPO -> "Grupo integral"; case RED -> "Red integral";
        };
        var detail = new ParticipationDetailResponseDTO(partId, category.name(), name, "REGISTRADA", null, null,
                null, List.of(), project ? new DirectProject(8801, "SYNTHETIC-PROJECT", name, "EN_EJECUCION",
                null, null, null, null) : null,
                project ? null : new Activity(activityId, name, null, specifics), List.of());
        var request = new InternalRequestResponseDTO(9101, partId, "EMITIDA", REQUESTED,
                new CertificateSummary(9501, "SYNTHETIC-6A-CERT", ISSUED));
        var signer = new Signer(HISTORICAL_SIGNER, SIGNER_PERSON, "Firmante ficticio", "image/png",
                LocalDateTime.of(2025, 1, 1, 0, 0), LocalDateTime.of(2025, 12, 31, 0, 0),
                LocalDateTime.of(2025, 1, 1, 10, 0), "INACTIVO");
        return new CertificateHistoricalReadData(request, 7101, null, 9101L, HISTORICAL_SIGNER, RECIPIENT,
                new Participation(7101, project ? 8801L : null, project ? null : activityId, detail), signer);
    }

    private static CertificateHistoricalReadData withRequest(CertificateHistoricalReadData d, InternalRequestResponseDTO r) {
        return replace(d, r, d.certificateRequestId(), d.certificateSignerId(), d.recipient(), d.participation(), d.signer());
    }
    private static CertificateHistoricalReadData withParticipation(CertificateHistoricalReadData d, Participation p) {
        return replace(d, d.request(), d.certificateRequestId(), d.certificateSignerId(), d.recipient(), p, d.signer());
    }
    private static CertificateHistoricalReadData replace(CertificateHistoricalReadData d, InternalRequestResponseDTO r,
                                                        Long certificateRequestId, Long certificateSignerId,
                                                        Person recipient, Participation participation, Signer signer) {
        return new CertificateHistoricalReadData(r, d.requestPersonId(), d.caseId(), certificateRequestId,
                certificateSignerId, recipient, participation, signer);
    }
    private static ParticipationDetailResponseDTO detail(ParticipationDetailResponseDTO d, long id, String category,
                                                        DirectProject project, Activity activity, List<RelatedProject> related) {
        return new ParticipationDetailResponseDTO(id, category, d.name(), d.participationStatus(), d.startDate(),
                d.endDate(), d.observation(), d.functions(), project, activity, related);
    }
}
