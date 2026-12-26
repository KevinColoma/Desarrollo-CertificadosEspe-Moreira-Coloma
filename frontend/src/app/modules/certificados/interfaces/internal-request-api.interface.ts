/**
 * Archivo: internal-request-api.interface.ts. Modulo: certificados.
 * Define el contrato REST de seguimiento y registro de una solicitud propia.
 */
export type InternalRequestStatus = 'REGISTRADA' | 'EN_REVISION' | 'OBSERVADA' | 'APROBADA'
  | 'DENEGADA' | 'EMITIDA' | 'CERRADA_SIN_EMISION';

export interface InternalRequestResponseDTO {
  requestId: number;
  participationId: number;
  status: InternalRequestStatus;
  requestedAt: string;
  certificate: { certificateId: number; identifier: string; issuedAt: string } | null;
}

export interface InternalRequestPageResponseDTO {
  items: InternalRequestResponseDTO[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
