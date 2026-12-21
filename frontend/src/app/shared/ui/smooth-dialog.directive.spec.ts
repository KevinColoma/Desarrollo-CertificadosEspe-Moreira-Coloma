/**
 * Archivo: smooth-dialog.directive.spec.ts. Modulo: certificados.
 * Solo cambia duracion PrimeNG, respetando movimiento reducido y controles.
 */
import { Dialog } from 'primeng/dialog';
import { SmoothDialogDirective } from './smooth-dialog.directive';

describe('Duración compartida de diálogos', () => {
  for (const reduced of [false, true]) {
    it(`respeta movimiento reducido=${reduced} sin cambiar bloqueos`, () => {
      spyOn(window, 'matchMedia').and.returnValue({ matches: reduced } as MediaQueryList);
      const dialog = { transitionOptions: '', closable: false, closeOnEscape: false, focusTrap: true } as Dialog;
      new SmoothDialogDirective(dialog);
      expect(dialog.transitionOptions).toBe(reduced ? '0ms' : '240ms cubic-bezier(0, 0, 0.2, 1)');
      expect(dialog.closable).toBeFalse(); expect(dialog.closeOnEscape).toBeFalse(); expect(dialog.focusTrap).toBeTrue();
    });
  }
});
