/**
 * Archivo: CertificateHistoricalReadAssembler.java. Modulo: certificados.
 * Valida hechos V2 propios/internos y la FK exacta del firmante, sin filtrar ACTIVO.
 * Sin bean, repositorio, conexion, imagen, generacion PDF o mutacion de datos.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapper;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateHistoricalReadData;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateHistoricalReadData.*;
import ec.edu.espe.sigi.certificates.core.model.research.ParticipationCategory;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import lombok.RequiredArgsConstructor;

import java.util.Objects;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.*;

@RequiredArgsConstructor
public final class CertificateHistoricalReadAssembler {
    private final OwnResourceAccess access;
    private final CertificateDocumentMapper mapper;

    public Facts assemble(CertificateHistoricalReadData data) {
        long ownerId = access.requireOwnerId(VIEW_OWN_INTERNAL_REQUESTS);
        access.requireOwnerId(VIEW_OWN_PARTICIPATIONS);
        // Autorizar antes de inspeccionar los hechos; no aceptar un actor desde el cliente.
        if (data == null || data.request() == null || data.requestPersonId() != ownerId || data.caseId() != null) {
            throw new ResourceNotFoundException("Solicitud no encontrada.");
        }
        var request = data.request();
        require(Objects.equals(data.certificateRequestId(), request.requestId()));
        require("EMITIDA".equals(request.status()) && request.certificate() != null);
        require(person(data.recipient()) && data.recipient().personId() == ownerId);
        require(data.participation() != null && data.participation().personId() == ownerId);
        validateParticipation(data.participation(), request.participationId());
        validateSigner(data.signer(), data.certificateSignerId());
        try {
            // El mapper existente valida los metadatos de emision; no se duplica su mapeo.
            return new Facts(mapper.toMetadata(request), data.recipient(), data.participation().detail(), data.signer());
        } catch (IllegalArgumentException | NullPointerException error) {
            throw incomplete();
        }
    }

    private static void validateSigner(Signer signer, Long referencedId) {
        require(signer != null && id(referencedId) && signer.signerId() == referencedId);
        require(person(signer.person()) && text(signer.position()) && signer.validFrom() != null
                && signer.registeredAt() != null);
        require("image/png".equals(signer.mediaType()) || "image/jpeg".equals(signer.mediaType()));
        // Son consistencias del CHECK V2, no una seleccion del director vigente.
        require(("ACTIVO".equals(signer.status()) && signer.validUntil() == null)
                || ("INACTIVO".equals(signer.status()) && signer.validUntil() != null));
        require(signer.validUntil() == null || signer.validUntil().isAfter(signer.validFrom()));
        // No decidir elegibilidad ni afirmar autorizacion de imagen por MIME/estado.
    }

    private static void validateParticipation(Participation source, long expectedId) {
        var detail = source.detail();
        require(detail != null && detail.participationId() == expectedId && text(detail.name())
                && text(detail.participationStatus()) && detail.functions() != null && detail.relatedProjects() != null);
        require(detail.functions().stream().allMatch(function -> function != null && text(function.name())));
        require(detail.relatedProjects().stream().allMatch(project ->
                project != null && id(project.projectId()) && text(project.name())));
        require(detail.startDate() == null || detail.endDate() == null || !detail.endDate().isBefore(detail.startDate()));
        ParticipationCategory category;
        try {
            category = ParticipationCategory.valueOf(detail.category());
        } catch (IllegalArgumentException | NullPointerException error) {
            throw incomplete();
        }
        if (category == ParticipationCategory.PROYECTO) {
            require(id(source.projectId()) && source.activityId() == null && detail.activity() == null
                    && detail.directProject() != null
                    && detail.directProject().projectId() == source.projectId()
                    && text(detail.directProject().name()) && detail.relatedProjects().isEmpty());
        } else {
            require(source.projectId() == null && id(source.activityId()) && detail.directProject() == null
                    && detail.activity() != null && detail.activity().activityId() == source.activityId()
                    && text(detail.activity().name()));
            CategoryDetails specifics = detail.activity().categoryDetails();
            require(switch (category) {
                case LIBRO -> specifics instanceof BookDetails b && id(b.bookId());
                case PUBLICACION -> specifics instanceof PublicationDetails p && id(p.publicationId());
                case GRUPO -> specifics instanceof GroupDetails g && id(g.groupId());
                case RED -> specifics instanceof NetworkDetails n && id(n.networkId());
                default -> false;
            });
        }
    }

    private static boolean person(Person person) {
        return person != null && id(person.personId()) && text(person.firstNames()) && text(person.lastNames());
    }

    private static boolean text(String value) { return value != null && !value.isBlank(); }
    private static boolean id(Long value) { return value != null && value > 0 && value <= 9_999_999_999L; }
    private static void require(boolean condition) { if (!condition) throw incomplete(); }
    private static IllegalStateException incomplete() {
        return new IllegalStateException("Incomplete or inconsistent historical certificate data.");
    }
}
