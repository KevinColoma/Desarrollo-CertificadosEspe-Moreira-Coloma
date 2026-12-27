import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, convertToParamMap, ParamMap, Router } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { DialogModule } from 'primeng/dialog';
import { DropdownModule } from 'primeng/dropdown';
import { InputTextModule } from 'primeng/inputtext';
import { PaginatorModule } from 'primeng/paginator';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject, of, Subject, throwError } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { ASSIGN_EXTERNAL_CASE, START_ASSIGNED_EXTERNAL_CASE, VIEW_ASSIGNED_EXTERNAL_CASES, VIEW_EXTERNAL_CASES, SessionPermissions,
  REVIEW_ASSIGNED_EXTERNAL_REQUEST, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE,
  REGISTER_EXTERNAL_CLARIFICATION, CLOSE_ASSIGNED_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { AdministrativeCaseDetail, AdministrativeCasePage } from '../../interfaces/administrative-case.interface';
import { AdministrativeCaseService } from '../../services/administrative-case.service';
import { AdministrativeCasesComponent } from './administrative-cases.component';

describe('Bandejas administrativas H2', () => {
  let fixture: ComponentFixture<AdministrativeCasesComponent>;
  let component: AdministrativeCasesComponent;
  let api: jasmine.SpyObj<AdministrativeCaseService>;
  let auth: jasmine.SpyObj<AuthService>;
  let router: jasmine.SpyObj<Router>;
  let session: BehaviorSubject<SessionPermissions | null>;
  let params: BehaviorSubject<ParamMap>;
  const received: AdministrativeCaseDetail = {
    caseInfo: { caseId: 12000, subject: 'Tres certificados', personId: 7701, applicantName: 'Exdocente Demo',
      receivedAt: '2026-01-01T09:00:00', state: 'RECIBIDO', analystId: null, analystName: null, assignerId: null, assignedAt: null, startedAt: null },
    summary: 'Tres participaciones', requests: [8301, 8302, 8303].map((participationId, index) => ({
      requestId: 10000 + index, participationId, state: 'REGISTRADA', category: 'LIBRO', title: 'Actividad',
      startDate: null, endDate: null, functions: ['AUTOR'],
    })),
  };
  const assigned: AdministrativeCaseDetail = { ...received, caseInfo: { ...received.caseInfo,
    state: 'ASIGNADO', analystId: 7603, analystName: 'Analista Uno', assignerId: 7602, assignedAt: '2026-12-06T10:00:00' } };
  const started: AdministrativeCaseDetail = { ...assigned, caseInfo: { ...assigned.caseInfo,
    state: 'EN_REVISION', startedAt: '2026-12-06T10:10:00' } };
  const page = (detail: AdministrativeCaseDetail): AdministrativeCasePage => ({ content: [detail.caseInfo], totalElements: 1, page: 0, size: 20 });
  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [VIEW_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE] });
    params = new BehaviorSubject(convertToParamMap({ caseId: '12000' }));
    api = jasmine.createSpyObj('AdministrativeCaseService', ['list', 'detail', 'analysts', 'assign', 'start', 'close']);
    auth = jasmine.createSpyObj('AuthService', ['isLocalMode', 'expireLocalSession', 'revokeLocalPermission'], { sessionPermissions$: session });
    router = jasmine.createSpyObj('Router', ['navigate']); router.navigate.and.returnValue(Promise.resolve(true));
    auth.isLocalMode.and.returnValue(true);
    api.list.and.returnValue(of(page(received))); api.detail.and.returnValue(of(received));
    api.analysts.and.returnValue(of([{ personId: 7603, name: 'Analista Uno' }, { personId: 7604, name: 'Analista Dos' }]));
    api.assign.and.returnValue(of(assigned)); api.start.and.returnValue(of(started));
    TestBed.configureTestingModule({
      imports: [CommonModule, ReactiveFormsModule, ButtonModule, TagModule, DialogModule, DropdownModule,
        InputTextModule, PaginatorModule, NoopAnimationsModule],
      declarations: [AdministrativeCasesComponent],
      schemas: [NO_ERRORS_SCHEMA], // El editor de revisiones tiene su propia prueba focalizada.
      providers: [{ provide: AdministrativeCaseService, useValue: api }, { provide: AuthService, useValue: auth },
        { provide: ActivatedRoute, useValue: { paramMap: params } }, { provide: Router, useValue: router },
        { provide: TECHNICAL_PDF_PREVIEW, useValue: true }],
    });
    create();
  });
  function create() {
    fixture = TestBed.createComponent(AdministrativeCasesComponent);
    component = fixture.componentInstance; fixture.detectChanges();
  }
  function asAnalyst() {
    api.list.and.returnValue(of(page(assigned))); api.detail.and.returnValue(of(assigned));
    session.next({ revision: 2, permissions: [VIEW_ASSIGNED_EXTERNAL_CASES, START_ASSIGNED_EXTERNAL_CASE] });
  }
  afterEach(() => { fixture.destroy(); session.complete(); params.complete(); });
  it('el director carga bandeja, detalle y tres participaciones sin token del recibo', () => {
    expect(api.list).toHaveBeenCalledWith(0, 20, jasmine.objectContaining({ query: null, state: null })); expect(api.detail).toHaveBeenCalledWith(12000);
    expect(component.detail?.requests.length).toBe(3);
    expect(fixture.nativeElement.textContent).toContain('Casos externos');
    expect(fixture.nativeElement.textContent).toContain('8303');
    expect(fixture.nativeElement.textContent).toContain('Asignar caso');
    expect(fixture.nativeElement.textContent).not.toContain('Iniciar atención');
  });
  it('integra tres editores solo para el analista autorizado y los retira al cambiar al director', () => {
    api.list.and.returnValue(of(page(started))); api.detail.and.returnValue(of(started));
    session.next({ revision: 2, permissions: [VIEW_ASSIGNED_EXTERNAL_CASES, REVIEW_ASSIGNED_EXTERNAL_REQUEST, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE] });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('app-external-request-review').length).toBe(3);
    session.next({ revision: 3, permissions: [VIEW_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE] }); fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('app-external-request-review').length).toBe(0);
  });
  it('asigna a un analista elegible y actualiza estado, responsable y fechas', () => {
    component.analyst.setValue(7603); component.assign(); fixture.detectChanges();
    expect(api.assign).toHaveBeenCalledWith(12000, 7603);
    expect(component.detail).toEqual(assigned); expect(component.cases?.content[0].state).toBe('ASIGNADO');
    expect(fixture.nativeElement.textContent).toContain('Caso asignado correctamente');
    expect(fixture.nativeElement.textContent).not.toContain('Asignar caso');
  });
  it('rechaza selección vacía o no incluida en el catálogo', () => {
    component.assign(); component.analyst.setValue(7303); component.assign();
    expect(api.assign).not.toHaveBeenCalled();
  });
  it('el analista inicia atención sin consultar el catálogo ni poder asignar', () => {
    api.analysts.calls.reset(); asAnalyst(); fixture.detectChanges();
    expect(api.analysts).not.toHaveBeenCalled(); component.assign(); expect(api.assign).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Iniciar atención');
    component.start(); fixture.detectChanges();
    expect(api.start).toHaveBeenCalledWith(12000); expect(component.detail).toEqual(started);
    expect(fixture.nativeElement.textContent).toContain('EN_REVISION');
    expect(fixture.nativeElement.textContent).not.toContain('Iniciar atención');
  });
  it('un segundo analista con detalle denegado no conserva datos del primero', () => {
    asAnalyst();
    api.list.and.returnValue(of({ content: [], totalElements: 0, page: 0, size: 20 }));
    api.detail.and.returnValue(throwError(() => ({ status: 404 })));
    session.next({ revision: 3, permissions: [VIEW_ASSIGNED_EXTERNAL_CASES, START_ASSIGNED_EXTERNAL_CASE] });
    fixture.detectChanges();
    expect(component.detail).toBeUndefined(); expect(component.cases?.content).toEqual([]);
    expect(fixture.nativeElement.textContent).not.toContain('Exdocente Demo');
    component.start(); expect(api.start).not.toHaveBeenCalled();
  });
  it('recupera el caso desde HTTP al recrear Angular y la ruta, sin depender de memoria previa', () => {
    fixture.destroy(); api.list.and.returnValue(of(page(started))); api.detail.and.returnValue(of(started));
    api.detail.calls.reset(); create();
    expect(api.detail).toHaveBeenCalledOnceWith(12000); expect(component.detail).toEqual(started);
    expect(fixture.nativeElement.textContent).toContain('EN_REVISION');
  });
  it('bloquea doble envío y reintenta exactamente el mismo analista ante respuesta incierta', () => {
    const pending = new Subject<AdministrativeCaseDetail>(); api.assign.and.returnValue(pending);
    component.analyst.setValue(7603); component.assign(); component.assign();
    expect(api.assign).toHaveBeenCalledTimes(1);
    pending.error({ status: 0 }); component.analyst.setValue(7604); api.assign.and.returnValue(of(assigned)); component.assign();
    expect(api.assign.calls.allArgs()).toEqual([[12000, 7603], [12000, 7603]]);
  });
  it('un conflicto permite actualizar, sin presentar éxito ni cambiar datos confirmados', () => {
    api.assign.and.returnValue(throwError(() => ({ status: 409, error: { message: 'El caso cambió. Actualiza el detalle.' } })));
    component.analyst.setValue(7603); component.assign();
    expect(component.message).toContain('Actualiza'); expect(component.detail?.caseInfo.state).toBe('RECIBIDO');
    api.detail.and.returnValue(of(assigned)); component.load(); expect(component.detail).toEqual(assigned);
  });
  it('limpia y cancela respuestas pendientes cuando cambia la sesión', () => {
    const pending = new Subject<AdministrativeCaseDetail>(); api.assign.and.returnValue(pending);
    component.analyst.setValue(7603); component.assign();
    session.next(null); pending.next(assigned); fixture.detectChanges();
    expect(component.detail).toBeUndefined(); expect(component.cases).toBeUndefined(); expect(component.pending).toBeUndefined();
    expect(component.analysts).toEqual([]); expect(component.allowed).toBeFalse();
    expect(fixture.nativeElement.textContent).not.toContain('Exdocente Demo');
  });
  it('no hace consultas en WSO2 aunque reciba nombres de capacidades', () => {
    auth.isLocalMode.and.returnValue(false); api.list.calls.reset(); api.detail.calls.reset();
    session.next({ revision: 2, permissions: [VIEW_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE] });
    expect(api.list).not.toHaveBeenCalled(); expect(api.detail).not.toHaveBeenCalled();
    expect(component.allowed).toBeFalse();
  });
  it('retira los datos ante revocación del permiso en backend', () => {
    api.detail.and.returnValue(throwError(() => ({ status: 403 }))); component.load();
    expect(component.detail).toBeUndefined(); expect(component.cases).toBeUndefined();
    expect(auth.revokeLocalPermission).toHaveBeenCalledWith(1, VIEW_EXTERNAL_CASES);
  });
  it('la navegación y paginación usan rutas del mismo módulo y consultas al servidor', () => {
    component.open(12000); expect(router.navigate).toHaveBeenCalledWith(['/certificados/casos', 12000]);
    api.list.and.returnValue(of({ ...page(received), totalElements: 21 }));
    component.load(); component.onPageChange({ page: 1 });
    expect(api.list.calls.mostRecent().args).toEqual([1, 20, jasmine.objectContaining({ query: null, state: null })]);
  });
  it('aplica filtros y pagina con tamaño configurable', () => {
    api.list.calls.reset();
    component.filterForm.setValue({ query: ' Demo ', state: 'EN_REVISION', analystId: 7603,
      from: '2026-01-01', to: '2026-12-31' });
    component.applyFilters();
    expect(api.list).toHaveBeenCalledWith(0, 20, { query: 'Demo', state: 'EN_REVISION', analystId: 7603,
      from: '2026-01-01', to: '2026-12-31' });
    component.onPageChange({ page: 1, rows: 10 });
    expect(api.list.calls.mostRecent().args).toEqual([1, 10, jasmine.objectContaining({ query: 'Demo' })]);
    component.clearFilters();
    expect(component.filtersActive).toBeFalse();
    expect(api.list.calls.mostRecent().args).toEqual([0, 10,
      { query: null, state: null, analystId: null, from: null, to: null }]);
  });
  it('refresca el detalle activo con una sola consulta al servidor', () => {
    api.list.calls.reset(); api.detail.calls.reset();
    component.refreshDetail();
    expect(api.list).toHaveBeenCalledOnceWith(0, 20, jasmine.objectContaining({ query: null, state: null }));
    expect(api.detail).toHaveBeenCalledOnceWith(12000);
  });
  function readyToClose() {
    const ready: AdministrativeCaseDetail = { ...started,
      requests: started.requests.map((request, index) => ({ ...request, state: index === 2 ? 'DENEGADA' : 'EMITIDA' })) };
    api.list.and.returnValue(of(page(ready))); api.detail.and.returnValue(of(ready));
    api.close.and.returnValue(of({ ...ready, caseInfo: { ...ready.caseInfo, state: 'CERRADO', closedAt: '2026-12-07T12:00:00' } }));
    session.next({ revision: 2, permissions: [VIEW_ASSIGNED_EXTERNAL_CASES, CLOSE_ASSIGNED_EXTERNAL_CASE,
      REVIEW_ASSIGNED_EXTERNAL_REQUEST, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE] });
    return ready;
  }
  it('cierra explícitamente y conserva consulta, fechas e historial disponibles', () => {
    readyToClose(); expect(api.close).not.toHaveBeenCalled(); expect(component.closeReady).toBeTrue();
    component.close(); fixture.detectChanges();
    expect(api.close).toHaveBeenCalledOnceWith(12000); expect(component.detail?.caseInfo.state).toBe('CERRADO');
    expect(fixture.nativeElement.textContent).toContain('07/12/2026');
    expect(component.canDownload).toBeTrue();
    expect(fixture.nativeElement.textContent).not.toContain('Cerrar caso');
  });
  it('no ofrece un cierre activo con solicitudes pendientes ni al director', () => {
    asAnalyst(); session.next({ revision: 3, permissions: [VIEW_ASSIGNED_EXTERNAL_CASES, CLOSE_ASSIGNED_EXTERNAL_CASE] });
    expect(component.closeReady).toBeFalse(); component.close(); expect(api.close).not.toHaveBeenCalled();
    session.next({ revision: 4, permissions: [VIEW_EXTERNAL_CASES, REGISTER_EXTERNAL_CLARIFICATION] });
    expect(component.canClose).toBeFalse(); component.close(); expect(api.close).not.toHaveBeenCalled();
  });
  it('bloquea el doble cierre y permite repetir exactamente tras respuesta incierta', () => {
    readyToClose(); const pending = new Subject<AdministrativeCaseDetail>(); api.close.and.returnValue(pending);
    component.close(); component.close(); expect(api.close).toHaveBeenCalledTimes(1);
    pending.error({ status: 0 }); component.close(); expect(api.close).toHaveBeenCalledTimes(2);
  });
  it('integra el formulario del analista únicamente en la solicitud observada', () => {
    const observedCase: AdministrativeCaseDetail = { ...started,
      requests: started.requests.map((request, index) => ({ ...request, state: index === 1 ? 'OBSERVADA' : 'DENEGADA' })) };
    api.list.and.returnValue(of(page(observedCase))); api.detail.and.returnValue(of(observedCase));
    session.next({ revision: 2, permissions: [VIEW_ASSIGNED_EXTERNAL_CASES, REGISTER_EXTERNAL_CLARIFICATION] }); fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('app-external-clarification').length).toBe(1);
    expect(fixture.nativeElement.querySelectorAll('app-external-request-review').length).toBe(0);
  });
  it('impide cierre con APROBADA y abre confirmación solo cuando todas están resueltas', () => {
    const ready = readyToClose();
    component.detail = { ...ready, requests: ready.requests.map((item, index) => index ? item : { ...item, state: 'APROBADA' }) };
    component.requestClose(); expect(component.closeVisible).toBeFalse(); expect(component.closeReady).toBeFalse();
    component.detail = ready; component.requestClose();
    expect(component.closeVisible).toBeTrue(); expect(api.close).not.toHaveBeenCalled();
    component.close(); expect(api.close).toHaveBeenCalledOnceWith(12000);
    expect(component.closeVisible).toBeFalse(); expect(component.closeClosing).toBeTrue();
  });
});
