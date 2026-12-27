/**
 * Archivo: NotificationPort.java. Modulo: certificados.
 * Contrato de avisos emitidos por los flujos; la implementacion por defecto no hace nada.
 */
package ec.edu.espe.sigi.certificates.core.service.notifications;

import java.util.UUID;

public interface NotificationPort {

    NotificationPort NO_OP = new NotificationPort() { };

    default void caseCreated(long caseId, String subject, long actorPersonId) { }

    default void caseAssigned(long caseId, long analystPersonId, long actorPersonId) { }

    default void caseStarted(long caseId, long actorPersonId) { }

    default void requestPendingSignature(long caseId, long requestId, long reviewId, long actorPersonId) { }

    default void requestObserved(long caseId, long requestId, long reviewId, long actorPersonId) { }

    default void requestDenied(long caseId, long requestId, long reviewId, long actorPersonId) { }

    default void clarificationRegistered(long caseId, long requestId, UUID retryKey, long actorPersonId) { }

    default void certificateSigned(long caseId, long requestId, long analystPersonId, String identifier,
                                   long actorPersonId) { }

    default void caseClosed(long caseId, long actorPersonId) { }

    default void internalCertificateIssued(long ownerPersonId, long requestId, String identifier) { }

    default void groupedCertificateIssued(long ownerPersonId, long groupedId, String identifier, int itemCount) { }

    default void accountCreated(long personId, String username) { }

    default void accountRolesUpdated(long personId, String username) { }

    default void accountStatusUpdated(long personId, String username, String status) { }

    default void accountPasswordReset(long personId, String username) { }
}
