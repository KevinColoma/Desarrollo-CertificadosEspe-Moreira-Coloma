/**
 * Archivo: technical-pdf-feature.synthetic.ts. Modulo: certificados.
 * Reemplazo exclusivo del build synthetic-pdf; no concede permisos al backend.
 */
import { InjectionToken } from '@angular/core';

export const TECHNICAL_PDF_PREVIEW = new InjectionToken<boolean>('TECHNICAL_PDF_PREVIEW', {
  providedIn: 'root', factory: () => true,
});
