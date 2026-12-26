import { CommonModule } from '@angular/common';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject, of, Subject, throwError } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { REGISTER_EXTERNAL_CLARIFICATION, SessionPermissions } from 'src/app/core/auth/auth.types';
import { ClarificationContext } from '../../interfaces/external-review.interface';
import { ClarificationService } from '../../services/clarification.service';
import { ExternalClarificationComponent } from './external-clarification.component';
import { NavigationStateDirective } from '../module-navigation/navigation-state';

describe('Aclaración externa del analista responsable', () => {
  let fixture: ComponentFixture<ExternalClarificationComponent>;
  let component: ExternalClarificationComponent;
  let api: jasmine.SpyObj<ClarificationService>;
  let auth: jasmine.SpyObj<AuthService>;
  let session: BehaviorSubject<SessionPermissions | null>;
  const initial: ClarificationContext = { caseId: 12000, requestId: 10001, state: 'OBSERVADA',
    observedReviewId: 13001, observedReason: 'Motivo original', clarification: null };
  const clarified: ClarificationContext = { ...initial, state: 'EN_REVISION', clarification: {
    clarificationId: 14000, observedReviewId: 13001, recordedBy: 7603, recordedAt: '2026-12-07T11:00:00',
    reference: 'CORREO-1', summary: 'Información del libro',
  } };
  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [REGISTER_EXTERNAL_CLARIFICATION] });
    api = jasmine.createSpyObj('ClarificationService', ['context', 'register']);
    api.context.and.returnValue(of(initial)); api.register.and.returnValue(of(clarified));
    auth = jasmine.createSpyObj('AuthService', ['isLocalMode', 'expireLocalSession', 'revokeLocalPermission'], { sessionPermissions$: session });
    auth.isLocalMode.and.returnValue(true);
    TestBed.configureTestingModule({ declarations: [ExternalClarificationComponent, NavigationStateDirective],
      imports: [CommonModule, ReactiveFormsModule, ButtonModule, DialogModule, NoopAnimationsModule],
      providers: [{ provide: ClarificationService, useValue: api }, { provide: AuthService, useValue: auth }] });
    fixture = TestBed.createComponent(ExternalClarificationComponent); component = fixture.componentInstance;
    for (const [key, value] of Object.entries({ caseId: 12000, requestId: 10001, participationId: 8302,
      caseState: 'EN_REVISION', requestState: 'OBSERVADA' })) fixture.componentRef.setInput(key, value);
    fixture.detectChanges();
  });
  afterEach(() => { fixture.destroy(); session.complete(); });
  function submit() {
    component.open(); component.form.setValue({ reference: 'CORREO-1', summary: 'Información del libro' }); component.submit();
  }
  it('muestra el motivo original y registra referencia/resumen con la revisión correcta', () => {
    const registered = spyOn(component.registered, 'emit');
    submit(); fixture.detectChanges();
    expect(api.register.calls.mostRecent().args.slice(0, 3)).toEqual([12000, 10001,
      { observedReviewId: 13001, reference: 'CORREO-1', summary: 'Información del libro' }]);
    expect(fixture.nativeElement.textContent).toContain('Motivo original');
    expect(fixture.nativeElement.textContent).toContain('CORREO-1');
    expect(fixture.nativeElement.textContent).toContain('EN_REVISION');
    expect(registered).toHaveBeenCalledTimes(1);
    expect(component.editable).toBeFalse();
  });
  it('no admite campos vacíos', () => {
    component.open(); component.submit(); expect(api.register).not.toHaveBeenCalled();
    expect(component.message).toContain('Completa');
  });
  it('bloquea doble clic y conserva UUID, revisión y cuerpo exactos al reintentar', () => {
    const pending = new Subject<ClarificationContext>(); api.register.and.returnValue(pending);
    submit(); component.submit(); expect(api.register).toHaveBeenCalledTimes(1);
    const first = api.register.calls.mostRecent().args;
    pending.error({ status: 0 }); component.form.setValue({ reference: 'OTRA', summary: 'Cambio' });
    api.register.and.returnValue(of(clarified)); component.submit();
    expect(api.register.calls.mostRecent().args).toEqual(first);
  });
  it('no declara éxito ante conflicto o falta de espacio V2', () => {
    api.register.and.returnValue(throwError(() => ({ status: 400, error: { message: 'No cabe completa; no se truncó.' } })));
    submit(); expect(component.message).toContain('No cabe completa');
    expect(component.context?.state).toBe('OBSERVADA'); expect(component.form.enabled).toBeTrue();
  });
  it('no permite aclarar al director o en WSO2 aunque manipulen la pantalla', () => {
    session.next({ revision: 2, permissions: ['CONFIRM_EXTERNAL_SIGNATURE'] });
    component.open(); component.submit(); expect(api.context).not.toHaveBeenCalled(); expect(api.register).not.toHaveBeenCalled();
    auth.isLocalMode.and.returnValue(false); session.next({ revision: 3, permissions: [REGISTER_EXTERNAL_CLARIFICATION] });
    component.open(); expect(api.context).not.toHaveBeenCalled();
  });
  it('cancela una respuesta pendiente al cambiar de identidad', () => {
    const pending = new Subject<ClarificationContext>(); api.register.and.returnValue(pending);
    submit(); session.next(null); pending.next(clarified);
    expect(component.context).toBeUndefined(); expect(component.pending).toBeUndefined(); expect(component.expanded).toBeFalse();
  });
  it('mantiene una aclaración ya registrada como consulta después del cierre', () => {
    fixture.componentRef.setInput('caseState', 'CERRADO'); fixture.componentRef.setInput('existing', clarified.clarification);
    api.context.and.returnValue(of(clarified)); fixture.detectChanges(); component.open(); fixture.detectChanges();
    expect(component.editable).toBeFalse(); expect(fixture.nativeElement.textContent).toContain('CORREO-1');
    component.submit(); expect(api.register).not.toHaveBeenCalled();
  });
  it('no reabre durante el cierre del diálogo', () => {
    component.open(); component.closeDialog(); component.open();
    expect(component.expanded).toBeFalse(); expect(component.closing).toBeTrue();
  });
  it('conserva una aclaración sin guardar si se cancela el cierre', () => {
    component.open(); component.form.markAsDirty();
    const confirm = spyOn(window, 'confirm').and.returnValue(false);
    component.closeDialog(); expect(component.expanded).toBeTrue();
    confirm.and.returnValue(true); component.closeDialog(); expect(component.expanded).toBeFalse();
  });
});
