/**
 * Archivo: navigation-state.ts. Modulo: certificados.
 * Proteccion compartida de salida para formularios y operaciones pendientes de la UI.
 */
import { Directive, HostListener, Injectable, Input, OnDestroy, inject } from '@angular/core';
import { CanDeactivateFn } from '@angular/router';

export interface NavigationState { dirty?: boolean; busy?: boolean; }
export function confirmDiscardChanges() {
  return window.confirm('Hay datos sin guardar. ¿Quieres salir y descartarlos?');
}
@Injectable({ providedIn: 'root' })
export class CertificateNavigationState {
  private readonly sources = new Set<() => NavigationState>();
  add(source: () => NavigationState) { this.sources.add(source); return () => this.sources.delete(source); }
  get busy() { return [...this.sources].some(source => source().busy); }
  get dirty() { return [...this.sources].some(source => source().dirty); }
  canLeave() {
    if (this.busy) return false;
    return !this.dirty || confirmDiscardChanges();
  }
}
@Directive({ selector: '[appNavigationState]' })
export class NavigationStateDirective implements OnDestroy {
  @Input() appNavigationState: NavigationState = {};
  private readonly state = inject(CertificateNavigationState);
  private readonly remove = this.state.add(() => this.appNavigationState);
  @HostListener('window:beforeunload', ['$event'])
  beforeUnload(event: BeforeUnloadEvent) {
    if (this.appNavigationState.busy || this.appNavigationState.dirty) {
      event.preventDefault(); event.returnValue = '';
    }
  }
  ngOnDestroy() { this.remove(); }
}
export const certificateLeaveGuard: CanDeactivateFn<unknown> = (_component, _current, _state, next) =>
  next?.url.startsWith('/login') || inject(CertificateNavigationState).canLeave();
