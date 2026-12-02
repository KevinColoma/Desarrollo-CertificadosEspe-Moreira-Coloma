/**
 * Archivo: internal-request-display.ts. Modulo: certificados.
 * Presenta estados y errores del registro y seguimiento sin exponer datos internos.
 */
import { TimeoutError } from 'rxjs';
import { InternalRequestStatus } from '../interfaces/internal-request-api.interface';
import { httpStatus } from './participation-error';

export const REQUEST_STATUS_LABELS: Record<InternalRequestStatus, string> = {
  REGISTRADA: 'Registrada',
  EN_REVISION: 'En revisión',
  OBSERVADA: 'Observada',
  APROBADA: 'Aprobada',
  DENEGADA: 'Denegada',
  EMITIDA: 'Emitida',
  CERRADA_SIN_EMISION: 'Cerrada sin emisión',
};

export function requestQueryError(error: unknown): string {
  return httpStatus(error) === 403
    ? 'No tienes permiso para consultar las solicitudes.'
    : 'No se pudieron consultar las solicitudes. Inténtalo de nuevo.';
}

export function registrationError(error: unknown): string {
  const status = httpStatus(error);
  if (error instanceof TimeoutError || status === 0 || status === 502 || status === 504) {
    return 'No se recibió la confirmación. Puedes reintentar para esta misma participación.';
  }
  switch (status) {
    case 400: return 'Los datos de la solicitud no son válidos.';
    case 403: return 'No se pudo autorizar el registro. Verifica tu sesión y tus permisos.';
    case 404: return 'La participación ya no está disponible.';
    case 409: return 'Ya existe una solicitud por otra vía para esta participación.';
    case 503: return 'El servicio de registro no está disponible. Inténtalo más tarde.';
    default: return 'No se pudo confirmar el registro de la solicitud.';
  }
}
