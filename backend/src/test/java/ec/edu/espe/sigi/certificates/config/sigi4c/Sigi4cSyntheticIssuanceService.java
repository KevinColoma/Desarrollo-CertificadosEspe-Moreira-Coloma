/**
 * Archivo: Sigi4cSyntheticIssuanceService.java. Modulo: certificados.
 * Evalua un escenario de laboratorio y registra emision en la transaccion del alta.
 * Solo classpath de pruebas/H2; sin firmantes, criterios institucionales o nuevo endpoint.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService.RegistrationContinuation;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.dao.TransientDataAccessResourceException;

import java.time.Clock;
import java.time.LocalDateTime;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.CREATE_OWN_INTERNAL_REQUEST;

final class Sigi4cSyntheticIssuanceService implements RegistrationContinuation {
    private final InternalRequestCommandRepository requests;
    private final Sigi4cSyntheticIssuanceRepository certificates;
    private final Sigi4cSyntheticIssuancePolicy policy;
    private final OwnResourceAccess access;
    private final Clock clock;
    private final Runnable afterCertificateInsert;

    Sigi4cSyntheticIssuanceService(InternalRequestCommandRepository requests,
                                 Sigi4cSyntheticIssuanceRepository certificates,
                                 OwnResourceAccess access, Clock clock) {
        this(requests, certificates, access, clock, () -> {});
    }

    // Punto de fallo solo para verificar rollback real H2, nunca una opcion HTTP.
    Sigi4cSyntheticIssuanceService(InternalRequestCommandRepository requests,
                                 Sigi4cSyntheticIssuanceRepository certificates,
                                 OwnResourceAccess access, Clock clock, Runnable afterCertificateInsert) {
        this.requests = requests;
        this.certificates = certificates;
        this.policy = new Sigi4cSyntheticIssuancePolicy();
        this.access = access;
        this.clock = clock;
        this.afterCertificateInsert = afterCertificateInsert;
    }

    @Override public void afterNewRegistration(long ownerId, long participationId) {
        if (ownerId != access.requireOwnerId(CREATE_OWN_INTERNAL_REQUEST)) {
            throw new org.springframework.security.access.AccessDeniedException("Synthetic owner mismatch.");
        }
        if (!policy.shouldDemonstrateIssuance(participationId)) return;
        try {
            if (!certificates.hasConsistentTarget(ownerId, participationId)) {
                throw new IllegalStateException("Inconsistent synthetic participation.");
            }
            var row = requests.findPrior(ownerId, participationId).orElseThrow().internalRequest();
            if (row == null || !"REGISTRADA".equals(row.status()) || row.certificate() != null) {
                throw new IllegalStateException("Unexpected synthetic request state.");
            }
            String identifier = "SYNTHETIC-LAB-" + row.requestId();
            var issuedAt = LocalDateTime.now(clock);
            certificates.insertCertificate(row.requestId(), identifier, issuedAt);
            afterCertificateInsert.run();
            certificates.markIssued(ownerId, row.requestId());
            var issued = requests.findPrior(ownerId, participationId).orElseThrow().internalRequest();
            var certificate = issued.certificate();
            new CertificateDocumentMetadata(issued.requestId(), participationId, certificate.certificateId(),
                    certificate.identifier(), issued.requestedAt().atZone(clock.getZone()).toOffsetDateTime(),
                    certificate.issuedAt().atZone(clock.getZone()).toOffsetDateTime());
        } catch (RuntimeException failure) {
            // La excepcion sale de la misma TransactionTemplate: revierte certificado Y solicitud.
            throw new TransientDataAccessResourceException("Synthetic issuance failed; registration rolled back.", failure);
        }
    }
}
