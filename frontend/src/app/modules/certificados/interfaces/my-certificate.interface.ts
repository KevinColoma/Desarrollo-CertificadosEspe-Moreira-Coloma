/**
 * Archivo: my-certificate.interface.ts. Modulo: certificados.
 * Historial de certificados emitidos al titular autenticado.
 */
export interface MyCertificateItem {
  kind: 'INDIVIDUAL' | 'GRUPAL';
  id: number;
  identifier: string;
  issuedAt: string;
  participationId: number | null;
  requestId: number | null;
  itemCount: number | null;
}
export interface MyCertificateQuery {
  page: number;
  size: number;
  kind: 'INDIVIDUAL' | 'GRUPAL' | null;
  query: string | null;
  year: number | null;
}
export interface MyCertificatePage {
  items: MyCertificateItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
