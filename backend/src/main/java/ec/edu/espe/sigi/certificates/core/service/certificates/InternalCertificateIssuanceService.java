/**
 * Archivo: InternalCertificateIssuanceService.java. Modulo: certificados.
 * Emite de forma inmediata el certificado de una solicitud interna registrada en la misma transaccion.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.repository.certificates.InternalCertificateIssuanceRepository;
import ec.edu.espe.sigi.certificates.core.repository.requests.InternalRequestCommandRepository;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService.RegistrationContinuation;
import ec.edu.espe.sigi.certificates.security.OwnResourceAccess;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.function.Supplier;

import static ec.edu.espe.sigi.certificates.core.model.identity.IdentityPermission.CREATE_OWN_INTERNAL_REQUEST;

public class InternalCertificateIssuanceService implements RegistrationContinuation {

    private final InternalRequestCommandRepository requests;
    private final InternalCertificateIssuanceRepository certificates;
    private final OwnResourceAccess access;
    private final Clock clock;
    private final Supplier<String> certificatePrefix;
    private final ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications;

    public InternalCertificateIssuanceService(InternalRequestCommandRepository requests,
                                              InternalCertificateIssuanceRepository certificates,
                                              OwnResourceAccess access, Clock clock,
                                              Supplier<String> certificatePrefix) {
        this(requests, certificates, access, clock, certificatePrefix, null);
    }

    public InternalCertificateIssuanceService(InternalRequestCommandRepository requests,
                                              InternalCertificateIssuanceRepository certificates,
                                              OwnResourceAccess access, Clock clock,
                                              Supplier<String> certificatePrefix,
                                              ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications) {
        this.requests = requests;
        this.certificates = certificates;
        this.access = access;
        this.clock = clock;
        this.certificatePrefix = certificatePrefix;
        this.notifications = notifications == null
                ? ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort.NO_OP : notifications;
    }

    @Override
    public void afterNewRegistration(long ownerId, long participationId) {
        if (ownerId != access.requireOwnerId(CREATE_OWN_INTERNAL_REQUEST)) {
            throw new AccessDeniedException("Internal request owner mismatch.");
        }
        if (!certificates.hasConsistentTarget(ownerId, participationId)) {
            throw new IllegalStateException("La participación no permite emitir un certificado consistente.");
        }
        var row = requests.findPrior(ownerId, participationId)
                .map(InternalRequestCommandRepository.PriorRequest::internalRequest)
                .orElseThrow(() -> new IllegalStateException("No se encontró la solicitud interna recién registrada."));
        if (!"REGISTRADA".equals(row.status()) || row.certificate() != null) {
            throw new IllegalStateException("Estado inesperado de la solicitud interna.");
        }
        LocalDateTime issuedAt = LocalDateTime.now(clock);
        String identifier = certificatePrefix.get() + "-" + issuedAt.getYear() + "-" + row.requestId();
        certificates.insertCertificate(row.requestId(), identifier, issuedAt);
        certificates.markIssued(ownerId, row.requestId());
        notifications.internalCertificateIssued(ownerId, row.requestId(), identifier);
    }
}
