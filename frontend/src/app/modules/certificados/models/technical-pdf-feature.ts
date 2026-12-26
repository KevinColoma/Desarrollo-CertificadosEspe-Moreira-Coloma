/**
 * Archivo: technical-pdf-feature.ts. Modulo: certificados.
 * La vista previa tecnica del certificado esta habilitada en el entorno local del modulo.
 */
import { InjectionToken } from '@angular/core';

export const TECHNICAL_PDF_PREVIEW = new InjectionToken<boolean>('TECHNICAL_PDF_PREVIEW', {
  providedIn: 'root', factory: () => true,
});
