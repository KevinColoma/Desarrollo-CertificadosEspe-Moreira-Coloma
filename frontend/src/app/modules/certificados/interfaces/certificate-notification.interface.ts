/**
 * Archivo: certificate-notification.interface.ts. Modulo: certificados.
 * Avisos personales persistidos por accion y estado de su consulta en la campana.
 */
export type CertificateNotificationKind =
  | 'CASE_CREATED'
  | 'CASE_ASSIGNED'
  | 'CASE_STARTED'
  | 'PENDING_SIGNATURE'
  | 'REQUEST_OBSERVED'
  | 'REQUEST_DENIED'
  | 'CLARIFICATION_REGISTERED'
  | 'SIGNED_CERTIFICATE'
  | 'CASE_CLOSED'
  | 'INTERNAL_CERTIFICATE_ISSUED'
  | 'GROUPED_CERTIFICATE_ISSUED'
  | 'ACCOUNT_CREATED'
  | 'ACCOUNT_ROLES_UPDATED'
  | 'ACCOUNT_STATUS_UPDATED'
  | 'ACCOUNT_PASSWORD_RESET';

export interface CertificateNotification {
  id: number;
  kind: CertificateNotificationKind;
  title: string;
  message: string;
  route: string | null;
  caseId: number | null;
  requestId: number | null;
  occurredAt: string;
  read: boolean;
}

export interface CertificateNotificationInbox {
  items: CertificateNotification[];
  total: number;
  unread: number;
}

export interface CertificateNotificationState extends CertificateNotificationInbox {
  visible: boolean;
  error: string;
}
