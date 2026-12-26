/**
 * Archivo: navigation-state.spec.ts. Modulo: certificados.
 * Regreso determinista, registro de cambios y proteccion de salida.
 */
import { EnvironmentInjector, runInInjectionContext } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CertificateNavigationState, NavigationStateDirective } from './navigation-state';

describe('Protección compartida de navegación', () => {
  let state: CertificateNavigationState;
  beforeEach(() => { state = TestBed.inject(CertificateNavigationState); });
  it('sale sin historial ni confirmación si no hay cambios', () => {
    const confirm = spyOn(window, 'confirm');
    expect(state.canLeave()).toBeTrue(); expect(confirm).not.toHaveBeenCalled();
  });
  it('bloquea operaciones pendientes incluso sin formulario sucio', () => {
    state.add(() => ({ busy: true }));
    expect(state.canLeave()).toBeFalse();
  });
  it('conserva los datos al cancelar y permite descartar explícitamente', () => {
    const remove = state.add(() => ({ dirty: true }));
    const confirm = spyOn(window, 'confirm').and.returnValue(false);
    expect(state.canLeave()).toBeFalse();
    confirm.and.returnValue(true); expect(state.canLeave()).toBeTrue();
    remove(); expect(state.dirty).toBeFalse();
  });
  it('previene el beforeunload cuando hay cambios pendientes', () => {
    const injector = TestBed.inject(EnvironmentInjector);
    const directive = runInInjectionContext(injector, () => new NavigationStateDirective());
    directive.appNavigationState = { dirty: true };
    const event = { preventDefault: jasmine.createSpy() } as unknown as BeforeUnloadEvent;
    directive.beforeUnload(event);
    expect(event.preventDefault).toHaveBeenCalled();
  });
});
