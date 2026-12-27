import { TestBed, ComponentFixture } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { MessageModule } from 'primeng/message';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { BehaviorSubject, Subject, of, throwError } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { REGISTER_EXTERNAL_CASE, SessionPermissions } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { ReceptionService } from '../../services/reception.service';
import { ReceptionComponent } from './reception.component';
import { ReceptionApplicant, ReceptionApplicantCandidate, ReceptionDetail }
  from '../../interfaces/reception.interface';
import { NavigationStateDirective } from '../../components/module-navigation/navigation-state';

describe('Recepción externa H2', () => {
  let fixture: ComponentFixture<ReceptionComponent>;
  let component: ReceptionComponent;
  let api: jasmine.SpyObj<ReceptionService>;
  let auth: jasmine.SpyObj<AuthService>;
  let session: BehaviorSubject<SessionPermissions | null>;
  const applicant: ReceptionApplicant = { personId: 7701, identification: 'SYNTHETIC-EXT-1', name: 'Exdocente Demo',
    participations: [8301, 8302, 8303].map(participationId => ({ participationId, category: 'LIBRO', title: 'Actividad' })) };
  const candidate: ReceptionApplicantCandidate = { personId: 7701, identification: 'SYNTHETIC-EXT-1',
    teacherId: 'T-7701', name: 'Exdocente Demo', email: 'ext@example.test', department: 'UGI',
    availableParticipations: 3 };
  const detail: ReceptionDetail = { caseId: 12000, personId: 7701, applicantName: 'Exdocente Demo', sender: 'external@example.test',
    subject: 'Pedido', summary: 'Tres certificados', receivedAt: '2026-01-01T09:00:00', state: 'ASIGNADO',
    requests: [8301, 8302, 8303].map((participationId, index) => ({ requestId: 10000 + index, participationId, state: 'REGISTRADA' })) };
  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [REGISTER_EXTERNAL_CASE] });
    api = jasmine.createSpyObj('ReceptionService', ['searchApplicants', 'applicant', 'register', 'detail']);
    auth = jasmine.createSpyObj('AuthService', ['isLocalMode', 'expireLocalSession', 'revokeLocalPermission'], { sessionPermissions$: session });
    auth.isLocalMode.and.returnValue(true);
    api.searchApplicants.and.returnValue(of([candidate]));
    api.applicant.and.returnValue(of(applicant)); api.register.and.returnValue(of(detail)); api.detail.and.returnValue(of(detail));
    TestBed.configureTestingModule({
      imports: [CommonModule, ReactiveFormsModule, ButtonModule, DialogModule, MessageModule, NoopAnimationsModule, RouterTestingModule],
      declarations: [ReceptionComponent, NavigationStateDirective],
      providers: [{ provide: ReceptionService, useValue: api }, { provide: AuthService, useValue: auth },
        { provide: TECHNICAL_PDF_PREVIEW, useValue: true }],
    });
    fixture = TestBed.createComponent(ReceptionComponent); component = fixture.componentInstance; fixture.detectChanges();
  });
  afterEach(() => { fixture.destroy(); session.complete(); });
  function fill() {
    component.search();
    component.form.setValue({ sender: 'external@example.test', subject: 'Pedido', summary: 'Tres certificados', receivedAt: '2026-01-01T09:00' });
    [8301, 8302, 8303].forEach(id => component.select(id, true));
  }
  it('consulta al exdocente y confirma las tres solicitudes con sus estados', () => {
    fill(); component.submit(); fixture.detectChanges();
    expect(api.applicant).toHaveBeenCalledWith('SYNTHETIC-EXT-1');
    expect(api.register.calls.mostRecent().args[0].participationIds).toEqual([8301, 8302, 8303]);
    expect(fixture.nativeElement.textContent).toContain('Caso 12000 registrado con 3 solicitudes');
    expect(fixture.nativeElement.textContent).toContain('ASIGNADO');
    expect(fixture.nativeElement.textContent).toContain('REGISTRADA');
  });
  it('bloquea envíos simultáneos y conserva clave y cuerpo tras una respuesta incierta', () => {
    const pending = new Subject<ReceptionDetail>(); api.register.and.returnValue(pending);
    fill(); component.submit(); component.submit();
    expect(api.register).toHaveBeenCalledTimes(1);
    const first = api.register.calls.mostRecent().args;
    pending.error({ status: 0 }); api.register.and.returnValue(of(detail));
    component.submit();
    expect(api.register.calls.mostRecent().args).toEqual(first);
    expect(component.result?.caseId).toBe(12000);
  });
  it('no envía formularios incompletos ni sin participaciones', () => {
    component.submit(); expect(api.register).not.toHaveBeenCalled();
    expect(component.message).toContain('Completa');
  });
  it('muestra conflicto sin confirmación y permite actualizar participaciones', () => {
    api.register.and.returnValue(throwError(() => ({ status: 409, error: { message: 'Ya existe una solicitud.' } })));
    fill(); component.submit();
    expect(component.result).toBeUndefined(); expect(component.message).toContain('Ya existe');
    expect(component.form.enabled).toBeTrue(); component.search();
    expect(api.applicant).toHaveBeenCalledTimes(2);
  });
  it('consulta la confirmación usando su clave, sin listado general', () => {
    fill(); component.submit(); const key = api.register.calls.mostRecent().args[1];
    component.refresh(); expect(api.detail).toHaveBeenCalledWith(12000, key);
  });
  it('limpia datos y cancela respuestas pendientes al cambiar de identidad', () => {
    const pending = new Subject<ReceptionDetail>(); api.register.and.returnValue(pending);
    fill(); component.submit(); session.next({ revision: 2, permissions: [] });
    pending.next(detail);
    expect(component.result).toBeUndefined(); expect(component.applicant).toBeUndefined();
    expect(component.allowed).toBeFalse(); expect(component.form.getRawValue().sender).toBe('');
  });
  it('deniega la pantalla y las operaciones sin permiso', () => {
    session.next({ revision: 2, permissions: [] }); fixture.detectChanges();
    component.search(); component.submit();
    expect(api.applicant).not.toHaveBeenCalled(); expect(api.register).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('No tienes acceso');
  });
  it('retira datos sensibles y el permiso local si el backend devuelve 403', () => {
    api.register.and.returnValue(throwError(() => ({ status: 403 })));
    fill(); component.submit(); fixture.detectChanges();
    expect(component.result).toBeUndefined(); expect(component.allowed).toBeFalse();
    expect(auth.revokeLocalPermission).toHaveBeenCalledWith(1, REGISTER_EXTERNAL_CASE);
    expect(fixture.nativeElement.textContent).toContain('Vuelve a iniciar sesión');
  });
  it('no activa recepción en WSO2 aunque se suministre el nombre de la capacidad', () => {
    auth.isLocalMode.and.returnValue(false);
    session.next({ revision: 2, permissions: [REGISTER_EXTERNAL_CASE] });
    component.search(); component.submit();
    expect(component.allowed).toBeFalse(); expect(api.applicant).not.toHaveBeenCalled();
    expect(api.register).not.toHaveBeenCalled();
  });
  it('filters and paginates participations preserving selection across pages', () => {
    const many: ReceptionApplicant = { ...applicant, participations: Array.from({ length: 8 }, (unused, index) => ({
      participationId: 9000 + index, category: index % 2 ? 'LIBRO' : 'RED', title: 'Actividad ' + index,
    })) };
    api.applicant.and.returnValue(of(many));
    component.search();
    expect(component.pagedParticipations.length).toBe(5);
    component.select(9000, true);
    component.participationPageChange(1);
    expect(component.participationPage).toBe(2);
    expect(component.selected).toContain(9000);
    component.onParticipationCategory({ target: { value: 'LIBRO' } } as unknown as Event);
    expect(component.filteredParticipations.length).toBe(4);
    expect(component.participationPage).toBe(1);
    component.selectFiltered(true);
    expect(component.selected.length).toBe(5);
    component.onParticipationQuery({ target: { value: 'Actividad 7' } } as unknown as Event);
    expect(component.filteredParticipations.length).toBe(1);
    component.onParticipationPageSize({ target: { value: '10' } } as unknown as Event);
    expect(component.participationPageSize).toBe(10);
    component.clearParticipationFilters();
    expect(component.participationFiltersActive).toBeFalse();
    expect(component.participationPage).toBe(1);
  });
  it('searches applicants by any criterion and lets the user choose among matches', () => {
    const other: ReceptionApplicantCandidate = { ...candidate, personId: 7702, identification: '1712345678',
      name: 'Otra Persona', email: 'otra@example.test', teacherId: null, department: 'UGI' };
    api.searchApplicants.and.returnValue(of([candidate, other]));
    component.applicantQuery.setValue('Exdocente');
    component.search();
    expect(api.searchApplicants).toHaveBeenCalledWith('Exdocente');
    expect(component.candidates.length).toBe(2);
    expect(api.applicant).not.toHaveBeenCalled();
    component.selectCandidate(other);
    expect(api.applicant).toHaveBeenCalledWith('1712345678');
    expect(component.selectedCandidate?.personId).toBe(7702);
    expect(component.candidates.length).toBe(0);
    component.clearApplicantSelection();
    expect(component.applicant).toBeUndefined();
    api.searchApplicants.and.returnValue(of([]));
    component.search();
    expect(component.candidatesSearched).toBeTrue();
    expect(component.candidates.length).toBe(0);
  });
  it('impide fechas futuras y correos fuera de .test antes de enviar', () => {
    component.search();
    component.form.setValue({ sender: 'docente@example.com', subject: 'Pedido', summary: 'Tres certificados', receivedAt: '2999-01-01T09:00' });
    component.form.markAllAsTouched();
    component.reviewRegistration();
    expect(component.confirmVisible).toBeFalse();
    expect(component.form.controls.receivedAt.hasError('future')).toBeTrue();
    expect(component.form.controls.sender.hasError('demoEmail')).toBeTrue();
    expect(component.message).toContain('fecha de recepción');
    component.form.controls.receivedAt.setValue('2026-01-01T09:00');
    component.form.controls.sender.setValue('  ');
    component.reviewRegistration();
    expect(component.form.controls.sender.hasError('blank')).toBeTrue();
    expect(api.register).not.toHaveBeenCalled();
  });
  it('valida antes de mostrar confirmación y no envía hasta confirmar', () => {
    component.reviewRegistration(); expect(component.confirmVisible).toBeFalse();
    fill(); component.reviewRegistration(); fixture.detectChanges();
    expect(component.confirmVisible).toBeTrue(); expect(api.register).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Confirmar registro');
    component.submit(); expect(api.register).toHaveBeenCalledTimes(1);
  });
  it('cancelar el modal no registra ni reabre durante onHide', () => {
    fill(); component.reviewRegistration(); component.closeConfirmation(); component.reviewRegistration();
    expect(component.confirmVisible).toBeFalse(); expect(api.register).not.toHaveBeenCalled();
  });
});
