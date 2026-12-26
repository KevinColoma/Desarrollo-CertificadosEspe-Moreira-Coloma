/**
 * Archivo: certificate-notification.interface.ts. Modulo: certificados.
 * Avisos reales del flujo externo y estado de su consulta en la campana.
 */
export interface CertificateNotification {
  requestId: number;
  caseId: number;
  kind: 'PENDING_SIGNATURE' | 'SIGNED_CERTIFICATE';
  message: string;
  occurredAt: string;
}
export interface CertificateNotificationInbox {
  items: CertificateNotification[];
  total: number;
}
export interface CertificateNotificationState extends CertificateNotificationInbox {
  visible: boolean;
  error: string;
}
