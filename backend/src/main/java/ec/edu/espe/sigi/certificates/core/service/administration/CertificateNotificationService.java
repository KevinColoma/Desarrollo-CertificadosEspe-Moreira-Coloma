/**
 * Archivo: CertificateNotificationService.java. Modulo: certificados.
 * Deriva avisos del flujo vigente sin crear eventos ni modificar las reglas de firma.
 */
package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.CertificateNotificationDTO.*;
import ec.edu.espe.sigi.certificates.core.exception.ResourceNotFoundException;
import ec.edu.espe.sigi.certificates.core.repository.administration.CertificateNotificationRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

public final class CertificateNotificationService {
    private final CertificateNotificationRepository repository;
    private final DirectorDemoService director;
    private final LongSupplier signer;
    private final LongSupplier analyst;
    private final BooleanSupplier enabled;
    private final TransactionTemplate read;
    private final TransactionTemplate write;

    public CertificateNotificationService(CertificateNotificationRepository repository, DirectorDemoService director,
            LongSupplier signer, LongSupplier analyst, PlatformTransactionManager manager) {
        this(repository, director, signer, analyst, manager, () -> true);
    }

    public CertificateNotificationService(CertificateNotificationRepository repository, DirectorDemoService director,
            LongSupplier signer, LongSupplier analyst, PlatformTransactionManager manager, BooleanSupplier enabled) {
        this.repository = repository;
        this.director = director;
        this.signer = signer;
        this.analyst = analyst;
        this.enabled = enabled;
        read = new TransactionTemplate(manager);
        read.setReadOnly(true);
        write = new TransactionTemplate(manager);
    }

    public Inbox inbox() {
        if (!enabled.getAsBoolean()) {
            return new Inbox(List.of(), 0);
        }
        boolean isDirector;
        try {
            signer.getAsLong();
            isDirector = true;
        } catch (AccessDeniedException denied) {
            isDirector = false;
        }
        if (isDirector) {
            // Misma consulta, autorizacion y conteo que la bandeja; hasta 100 entradas en el menu.
            var pending = director.pending(0, 100);
            return new Inbox(pending.content().stream().map(item -> new Item(item.requestId(), item.caseId(),
                    Kind.PENDING_SIGNATURE, "Tienes un certificado pendiente de firma.", item.reviewedAt())).toList(),
                    pending.totalElements());
        }
        long actor = analyst.getAsLong();
        return read.execute(status -> {
            var items = repository.unread(actor).stream().map(item -> new Item(item.requestId(), item.caseId(),
                    Kind.SIGNED_CERTIFICATE, "El certificado del caso " + item.caseId()
                            + " ya fue firmado. El PDF está disponible.", item.confirmedAt())).toList();
            return new Inbox(items, items.size());
        });
    }

    public void markRead(long requestId) {
        long actor = analyst.getAsLong();
        write.executeWithoutResult(status -> {
            if (!repository.markRead(actor, requestId)) {
                throw new ResourceNotFoundException("No se encontró la notificación.");
            }
        });
    }
}
