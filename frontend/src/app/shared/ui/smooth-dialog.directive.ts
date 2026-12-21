/**
 * Archivo: smooth-dialog.directive.ts. Modulo: certificados.
 * Duracion uniforme con la API publica PrimeNG; conserva foco, eventos y bloqueo.
 */
import { Directive } from '@angular/core';
import { Dialog } from 'primeng/dialog';

@Directive({ selector: 'p-dialog', standalone: true })
export class SmoothDialogDirective {
  constructor(dialog: Dialog) {
    dialog.transitionOptions = window.matchMedia('(prefers-reduced-motion: reduce)').matches
      ? '0ms' : '240ms cubic-bezier(0, 0, 0.2, 1)';
  }
}
