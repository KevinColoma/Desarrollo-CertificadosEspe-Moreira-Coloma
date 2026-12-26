import { TestBed, ComponentFixture, fakeAsync, flushMicrotasks, tick } from '@angular/core/testing';
import { CommonModule } from '@angular/common';
import { ReactiveFormsModule } from '@angular/forms';
import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { ButtonModule } from 'primeng/button';
import { TagModule } from 'primeng/tag';
import { DialogModule } from 'primeng/dialog';
import { MessageModule } from 'primeng/message';
import { NavigationStateDirective } from '../module-navigation/navigation-state';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject, of, Subject, throwError } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { SessionPermissions, REVIEW_ASSIGNED_EXTERNAL_REQUEST as REVIEW, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE as DOWNLOAD } from 'src/app/core/auth/auth.types';
import { ExternalReviewService } from '../../services/external-review.service';
import { ExternalReviewHistory } from '../../interfaces/external-review.interface';
import { ExternalRequestReviewComponent } from './external-request-review.component';

describe('Revisión individual externa', () => {
  let fixture: ComponentFixture<ExternalRequestReviewComponent>;
  let component: ExternalRequestReviewComponent;
  let api: jasmine.SpyObj<ExternalReviewService>;
  let auth: jasmine.SpyObj<AuthService>;
  let session: BehaviorSubject<SessionPermissions | null>;
  const empty: ExternalReviewHistory = { caseId: 12000, requestId: 10000, state: 'REGISTRADA', certificate: null, reviews: [] };
  const issued: ExternalReviewHistory = { ...empty, state: 'EMITIDA',
    certificate: { certificateId: 14000, identifier: 'SYNTHETIC-EXT-LAB-10000', issuedAt: '2026-12-06T11:00:00' },
    reviews: [{ reviewId: 13000, analystId: 7603, reviewedAt: '2026-12-06T11:00:00', resolution: 'EMITIR', reason: 'Ensayo' }] };
  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [REVIEW, DOWNLOAD] });
    api = jasmine.createSpyObj('ExternalReviewService', ['history', 'decide', 'download', 'preview']);
    auth = jasmine.createSpyObj('AuthService', ['isLocalMode', 'expireLocalSession', 'revokeLocalPermission'], { sessionPermissions$: session });
    auth.isLocalMode.and.returnValue(true); api.history.and.returnValue(of(empty)); api.decide.and.returnValue(of(issued));
    TestBed.configureTestingModule({
      declarations: [ExternalRequestReviewComponent, NavigationStateDirective], imports: [CommonModule, ReactiveFormsModule, ButtonModule, TagModule, DialogModule, MessageModule, NoopAnimationsModule],
      providers: [{ provide: ExternalReviewService, useValue: api }, { provide: AuthService, useValue: auth }],
    });
    fixture = TestBed.createComponent(ExternalRequestReviewComponent); component = fixture.componentInstance;
    for (const [key, value] of Object.entries({ caseId: 12000, requestId: 10000, participationId: 8301,
      requestState: 'REGISTRADA', caseState: 'EN_REVISION', canReview: true, canDownload: true })) fixture.componentRef.setInput(key, value);
    fixture.detectChanges();
  });
  afterEach(() => { fixture.destroy(); session.complete(); });
  function decide() { component.open(); component.form.setValue({ resolution: 'EMITIR', reason: 'Ensayo' }); component.submit(); }
  it('abre historial, emite individualmente y muestra la decisión confirmada y el PDF', () => {
    const resolved = spyOn(component.resolved, 'emit'); decide(); fixture.detectChanges();
    expect(api.decide).toHaveBeenCalledWith(12000, 10000, { resolution: 'EMITIR', reason: 'Ensayo' });
    expect(component.state).toBe('EMITIDA'); expect(resolved).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.textContent).toContain('EMITIR');
    expect(fixture.nativeElement.textContent).toContain('Ensayo');
    expect(fixture.nativeElement.textContent).toContain('Vista previa y descarga');
    expect(fixture.nativeElement.textContent).not.toContain('Confirmar decisión');
  });
  it('valida resolución y motivo antes de enviar', () => {
    component.open();
    component.form.setValue({ resolution: '', reason: '' }); component.submit();
    expect(component.message).toContain('Selecciona una resolución');
    component.form.setValue({ resolution: 'EMITIR', reason: 'x'.repeat(1001) }); component.submit();
    expect(component.message).toContain('Revisa la resolución');
  });
  it('exige motivo para observar o no emitir sin inventar reglas de elegibilidad', () => {
    component.open();
    for (const resolution of ['OBSERVAR', 'NO_EMITIR'] as const) {
      component.form.setValue({ resolution, reason: '  ' }); component.submit();
    }
    expect(api.decide).not.toHaveBeenCalled(); expect(component.message).toContain('motivo');
    fixture.detectChanges();
    expect(component.messageSeverity).toBe('warn');
    expect(fixture.nativeElement.querySelector('.p-inline-message-warn')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('El motivo es obligatorio');
  });
  it('no muestra advertencias prematuras y distingue información y éxito con iconos', () => {
    component.open(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.p-inline-message-info')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.p-inline-message-warn')).toBeNull();
    component.form.setValue({ resolution: 'EMITIR', reason: '' }); component.submit(); fixture.detectChanges();
    expect(component.messageSeverity).toBe('success');
    expect(fixture.nativeElement.querySelector('.p-inline-message-success .p-inline-message-icon')).not.toBeNull();
  });
  it('permite emitir sin justificación adicional', () => {
    component.open(); component.form.setValue({ resolution: 'EMITIR', reason: '' }); component.submit();
    expect(api.decide.calls.mostRecent().args[2]).toEqual({ resolution: 'EMITIR', reason: '' });
  });
  it('conserva estado y motivo observado, sin ofrecer PDF ni segunda revisión', () => {
    const observed: ExternalReviewHistory = { ...issued, state: 'OBSERVADA', certificate: null,
      reviews: [{ ...issued.reviews[0], resolution: 'OBSERVAR', reason: 'Faltan datos del libro' }] };
    api.history.and.returnValue(of(observed)); component.open(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Faltan datos del libro');
    expect(fixture.nativeElement.textContent).not.toContain('Descargar PDF');
    expect(fixture.nativeElement.textContent).not.toContain('Confirmar decisión');
    component.download(); expect(api.download).not.toHaveBeenCalled();
  });
  it('una solicitud denegada muestra motivo e historial pero no descarga ni nueva decisión', () => {
    api.history.and.returnValue(of({ ...issued, state: 'DENEGADA', certificate: null,
      reviews: [{ ...issued.reviews[0], resolution: 'NO_EMITIR', reason: 'Motivo de no emisión' }] }));
    component.open(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Motivo de no emisión');
    expect(fixture.nativeElement.textContent).not.toContain('Descargar PDF');
    expect(fixture.nativeElement.textContent).not.toContain('Confirmar decisión');
    component.download(); expect(api.download).not.toHaveBeenCalled();
  });
  it('bloquea doble clic y conserva exactamente la decisión ante una respuesta incierta', () => {
    const pending = new Subject<ExternalReviewHistory>(); api.decide.and.returnValue(pending);
    decide(); component.submit(); expect(api.decide).toHaveBeenCalledTimes(1);
    pending.error({ status: 0 }); component.form.setValue({ resolution: 'NO_EMITIR', reason: 'Cambio' });
    api.decide.and.returnValue(of(issued)); component.submit();
    expect(api.decide.calls.allArgs()).toEqual([
      [12000, 10000, { resolution: 'EMITIR', reason: 'Ensayo' }],
      [12000, 10000, { resolution: 'EMITIR', reason: 'Ensayo' }],
    ]);
  });
  it('muestra conflicto sin simular una emisión exitosa', () => {
    api.decide.and.returnValue(throwError(() => ({ status: 409, error: { message: 'Ya fue resuelta. Actualiza.' } })));
    decide(); expect(component.message).toContain('Actualiza'); expect(component.history?.state).toBe('REGISTRADA');
  });
  it('cancela respuestas y limpia historial al cambiar de identidad', () => {
    const pending = new Subject<ExternalReviewHistory>(); api.decide.and.returnValue(pending);
    decide(); session.next(null); pending.next(issued);
    expect(component.history).toBeUndefined(); expect(component.pending).toBeUndefined();
    expect(component.expanded).toBeFalse();
  });
  it('no permite resolver ni descargar al director ni en WSO2', () => {
    session.next({ revision: 2, permissions: ['VIEW_EXTERNAL_CASES', 'ASSIGN_EXTERNAL_CASE'] });
    component.open(); component.submit(); component.download();
    expect(api.history).not.toHaveBeenCalled(); expect(api.decide).not.toHaveBeenCalled();
    auth.isLocalMode.and.returnValue(false); session.next({ revision: 3, permissions: [REVIEW, DOWNLOAD] });
    component.open(); expect(api.history).not.toHaveBeenCalled();
  });
  it('revalida permisos tras un rechazo backend y no mantiene datos sensibles', () => {
    api.history.and.returnValue(throwError(() => ({ status: 403 }))); component.open();
    expect(component.history).toBeUndefined(); expect(auth.revokeLocalPermission).toHaveBeenCalledWith(1, REVIEW);
  });
  it('abre la vista previa embebida y solo descarga el PDF final al pulsar Descargar PDF', fakeAsync(() => {
    spyOn(URL, 'createObjectURL').and.returnValue('blob:preview-external');
    spyOn(URL, 'revokeObjectURL'); const click = spyOn(HTMLAnchorElement.prototype, 'click').and.stub();
    spyOn(Blob.prototype, 'text').and.resolveTo('%PDF-');
    api.preview.and.returnValue(of(new HttpResponse({ body: new Blob(['%PDF-preview'], { type: 'application/pdf' }),
      headers: new HttpHeaders({ 'Content-Type': 'application/pdf' }) })));
    api.download.and.returnValue(of(new HttpResponse({ body: new Blob(['%PDF-final'], { type: 'application/pdf' }),
      headers: new HttpHeaders({ 'Content-Type': 'application/pdf' }) })));
    decide(); component.openPreview(); flushMicrotasks(); fixture.detectChanges();
    expect(api.preview).toHaveBeenCalledWith(12000, 10000);
    expect(click).not.toHaveBeenCalled();
    expect(component.downloadOpen).toBeTrue();
    expect(component.previewUrl).toBeTruthy();
    expect(fixture.nativeElement.querySelector('iframe.pdf-preview-frame')).toBeTruthy();
    component.download(); flushMicrotasks(); tick(1000);
    expect(api.download).toHaveBeenCalledWith(12000, 10000);
    expect(click).toHaveBeenCalledTimes(1);
    expect(component.downloadOpen).toBeFalse();
  }));
  it('descarga un PDF validado, usa nombre seguro y libera la URL', fakeAsync(() => {
    spyOn(URL, 'createObjectURL').and.returnValue('blob:external-preview');
    const revoke = spyOn(URL, 'revokeObjectURL'); const click = spyOn(HTMLAnchorElement.prototype, 'click').and.stub();
    spyOn(Blob.prototype, 'text').and.resolveTo('%PDF-');
    api.download.and.returnValue(of(new HttpResponse({ body: new Blob(['%PDF-synthetic'], { type: 'application/pdf' }),
      headers: new HttpHeaders({ 'Content-Type': 'application/pdf' }) })));
    decide(); component.download(); flushMicrotasks(); tick(1000);
    expect(api.download).toHaveBeenCalledWith(12000, 10000);
    expect(click).toHaveBeenCalledTimes(1); expect(revoke).toHaveBeenCalledWith('blob:external-preview');
  }));
  it('un error técnico de descarga no reenvía decisiones ni altera el historial confirmado', () => {
    decide(); api.download.and.returnValue(throwError(() => ({ status: 503 })));
    component.download();
    expect(component.history).toEqual(issued); expect(component.message).toContain('emisión confirmada se conserva');
    expect(api.decide).toHaveBeenCalledTimes(1);
  });
  it('rechaza una respuesta no PDF sin crear un enlace de descarga', () => {
    const created = spyOn(URL, 'createObjectURL');
    decide(); api.download.and.returnValue(of(new HttpResponse({ body: new Blob(['html'], { type: 'text/html' }),
      headers: new HttpHeaders({ 'Content-Type': 'text/html' }) })));
    component.download();
    expect(created).not.toHaveBeenCalled(); expect(component.history).toEqual(issued);
    expect(component.message).toContain('emisión confirmada se conserva');
  });
  it('consulta la aclaración y envía el control de versión para la segunda revisión sin borrar OBSERVAR', () => {
    const reopened: ExternalReviewHistory = { ...empty, state: 'EN_REVISION',
      reviews: [{ ...issued.reviews[0], resolution: 'OBSERVAR', reason: 'Motivo original' }],
      clarification: { clarificationId: 14000, observedReviewId: 13000, recordedBy: 7602,
        recordedAt: '2026-12-07T11:00:00', reference: 'CORREO-1', summary: 'Datos del libro' } };
    const final: ExternalReviewHistory = { ...issued, clarification: reopened.clarification,
      reviews: [...reopened.reviews, { ...issued.reviews[0], reviewId: 13001 }] };
    fixture.componentRef.setInput('requestState', 'EN_REVISION'); api.history.and.returnValue(of(reopened));
    api.decide.and.returnValue(of(final)); fixture.detectChanges(); component.open();
    expect(component.form.enabled).toBeTrue();
    component.form.setValue({ resolution: 'EMITIR', reason: 'Segunda revisión' }); component.submit(); fixture.detectChanges();
    expect(api.decide.calls.mostRecent().args[2]).toEqual({ resolution: 'EMITIR', reason: 'Segunda revisión', expectedReviewId: 13000 });
    expect(fixture.nativeElement.textContent).toContain('Motivo original');
    expect(fixture.nativeElement.textContent).toContain('CORREO-1');
    expect(component.history?.reviews.length).toBe(2);
  });
  it('después del cierre consulta el historial pero no envía nuevas decisiones', () => {
    api.history.and.returnValue(of(issued)); fixture.componentRef.setInput('caseState', 'CERRADO');
    fixture.componentRef.setInput('requestState', 'EMITIDA'); fixture.detectChanges(); component.open(); component.submit();
    expect(component.editable).toBeFalse(); expect(api.decide).not.toHaveBeenCalled();
    expect(component.history).toEqual(issued);
  });
  it('muestra APROBADA como pendiente de firma sin ofrecer descarga ni permitir otra decisión', () => {
    api.decide.and.returnValue(of({ ...issued, state: 'APROBADA', certificate: null }));
    decide(); fixture.detectChanges();
    expect(component.state).toBe('APROBADA');
    expect(fixture.nativeElement.textContent).toContain('pendiente de firma');
    expect(fixture.nativeElement.textContent).not.toContain('Descargar PDF');
    component.download(); expect(api.download).not.toHaveBeenCalled();
    expect(component.editable).toBeFalse();
  });
  it('mantiene el diálogo cerrado hasta onHide para evitar reapertura durante la animación', () => {
    component.open(); component.closeDialog(); component.open();
    expect(component.expanded).toBeFalse(); expect(component.closing).toBeTrue();
    component.closing = false; component.open(); expect(component.expanded).toBeTrue();
  });
  it('no descarta una revisión sin guardar al cancelar el cierre', () => {
    component.open(); component.form.markAsDirty();
    const confirm = spyOn(window, 'confirm').and.returnValue(false);
    component.closeDialog(); expect(component.expanded).toBeTrue();
    confirm.and.returnValue(true); component.closeDialog(); expect(component.expanded).toBeFalse();
  });
});
