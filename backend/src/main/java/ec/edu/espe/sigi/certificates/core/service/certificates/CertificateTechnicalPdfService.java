/**
 * Archivo: CertificateTechnicalPdfService.java. Modulo: certificados.
 * Reutiliza el seguimiento autorizado y prepara un PDF tecnico, sin emitir ni persistir.
 * Sin registro automatico: solo el host sintetico de pruebas ensambla este servicio.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.mapper.certificates.CertificateDocumentMapper;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.core.repository.identity.PersonIdentityReader;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.VIEW_OWN_INTERNAL_REQUESTS;

public class CertificateTechnicalPdfService {

    private final InternalRequestQueryService requests;
    private final CertificateDocumentMapper mapper;
    private final CertificatePdfGenerator generator;
    private final ParticipationQueryService portfolio;
    private final PersonIdentityReader people;
    private final OwnResourceAccess access;

    public CertificateTechnicalPdfService(InternalRequestQueryService requests, CertificateDocumentMapper mapper,
                                         CertificatePdfGenerator generator) {
        this(requests, mapper, generator, null, null, null);
    }

    // El host H2 opt-in compone los lectores existentes; no es un lector institucional.
    public CertificateTechnicalPdfService(InternalRequestQueryService requests, CertificateDocumentMapper mapper,
                                         CertificatePdfGenerator generator, ParticipationQueryService portfolio,
                                         PersonIdentityReader people, OwnResourceAccess access) {
        this.requests = requests; this.mapper = mapper; this.generator = generator;
        this.portfolio = portfolio; this.people = people; this.access = access;
    }

    public byte[] generate(long requestId) {
        // detail resuelve persona/capacidad en backend y oculta ajenos/externos con 404.
        var request = requests.detail(requestId);
        if (!"EMITIDA".equals(request.status()) || request.certificate() == null) {
            throw new BusinessException("La vista previa técnica requiere una solicitud emitida con certificado.");
        }
        var metadata = mapper.toMetadata(request);
        if (portfolio == null) return generator.generate(metadata);
        var recipient = people.findById(access.requireOwnerId(VIEW_OWN_INTERNAL_REQUESTS)).orElseThrow();
        return generator.generate(metadata, new CertificatePreviewContext(
                recipient.firstNames() + " " + recipient.lastNames(), portfolio.detail(request.participationId())));
    }
}
