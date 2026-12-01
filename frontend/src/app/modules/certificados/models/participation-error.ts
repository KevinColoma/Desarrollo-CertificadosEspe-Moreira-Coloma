/**
 * Archivo: participation-error.ts. Modulo: certificados.
 * Traduce los errores HTTP de lectura sin exponer el cuerpo del servidor.
 */
import { HttpErrorResponse } from '@angular/common/http';

export type AccessFailure = 401 | 403;

export function httpStatus(error: unknown): number | undefined {
  return error instanceof HttpErrorResponse ? error.status : undefined;
}

export function participationError(status: number | undefined, detail = false): string {
  switch (status) {
    case 400: return 'La consulta no es válida.';
    case 404: return detail ? 'Participación no disponible.' : 'El servicio de portafolio no está disponible en este entorno.';
    case 503: return 'El servicio de participaciones no está disponible en este momento.';
    case 0:
    case 502:
    case 504: return 'No se pudo conectar con el servicio de participaciones.';
    default: return 'No se pudo completar la consulta de participaciones.';
  }
}
