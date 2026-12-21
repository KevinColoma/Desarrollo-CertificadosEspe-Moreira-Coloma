/**
 * Archivo: CertificateHistoricalReadData.java. Modulo: certificados.
 * Hechos de lectura con sus referencias V2 explicitas; no incluye imagen ni plantilla.
 * No es payload HTTP, snapshot de emision o documento listo para generar.
 */
package ec.edu.espe.sigi.certificates.core.model.certificates;

import ec.edu.espe.sigi.certificates.core.dto.requests.InternalRequestResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public record CertificateHistoricalReadData(
        InternalRequestResponseDTO request, long requestPersonId, Long caseId,
        Long certificateRequestId, Long certificateSignerId,
        Person recipient, Participation participation, Signer signer
) {
    /** Solo identidad minima leida de PERSONA, no displayName del host ni datos congelados. */
    public record Person(long personId, String firstNames, String lastNames) {}

    /** FK originales de PARTICIPACION mas el DTO de detalle ya existente. */
    public record Participation(long personId, Long projectId, Long activityId,
                                ParticipationDetailResponseDTO detail) {}

    /** Metadatos de una version de DIRECTOR_FIRMANTE; deliberadamente sin BLOB. */
    public record Signer(long signerId, Person person, String position, String mediaType,
                         LocalDateTime validFrom, LocalDateTime validUntil, LocalDateTime registeredAt, String status) {}

    public enum MissingEvidence {
        APPROVED_CONTENT,
        HISTORICAL_TEMPLATE_BINDING,
        EMISSION_DATA_SNAPSHOT_OR_EQUIVALENT_EVIDENCE,
        AUTHORIZED_HISTORICAL_SIGNATURE
    }

    /**
     * Vinculos comprobados, pero nombres/actividad son datos actuales, no historicos probados.
     * No tiene conversion a PDF institucional ni campo que permita declararlo aprobado.
     */
    public record Facts(CertificateDocumentMetadata certificate, Person currentRecipient,
                        ParticipationDetailResponseDTO currentParticipation, Signer referencedSigner) {
        public Facts {
            // Copia defensiva del DTO reutilizado; evita alterar las colecciones tras validar.
            var p = currentParticipation;
            currentParticipation = new ParticipationDetailResponseDTO(p.participationId(), p.category(), p.name(),
                    p.participationStatus(), p.startDate(), p.endDate(), p.observation(), List.copyOf(p.functions()),
                    p.directProject(), p.activity(), List.copyOf(p.relatedProjects()));
        }

        public Set<MissingEvidence> missingInstitutionalEvidence() {
            return Set.of(MissingEvidence.APPROVED_CONTENT, MissingEvidence.HISTORICAL_TEMPLATE_BINDING,
                    MissingEvidence.EMISSION_DATA_SNAPSHOT_OR_EQUIVALENT_EVIDENCE,
                    MissingEvidence.AUTHORIZED_HISTORICAL_SIGNATURE);
        }
    }
}
