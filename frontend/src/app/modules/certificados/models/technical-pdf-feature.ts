/**
 * Archivo: technical-pdf-feature.ts. Modulo: certificados.
 * Descarga tecnica deshabilitada en los builds normales y Oracle.
 */
import { InjectionToken } from '@angular/core';

export const TECHNICAL_PDF_PREVIEW = new InjectionToken<boolean>('TECHNICAL_PDF_PREVIEW', {
  providedIn: 'root', factory: () => false,
});
