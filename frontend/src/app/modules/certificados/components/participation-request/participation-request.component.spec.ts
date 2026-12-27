/**
 * Archivo: participation-request.component.spec.ts. Modulo: certificados.
 * Alta simulada con el servicio HTTP existente: confirmacion, duplicados, seguimiento y PDF.
 * Solo API doble; no escribe en la H2 manual del usuario ni sustituye su recorrido.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject } from 'rxjs';
import { CREATE_OWN_INTERNAL_REQUEST, SessionPermissions, VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { InternalRequestResponseDTO } from '../../interfaces/internal-request-api.interface';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { TechnicalPdfPreviewComponent } from '../technical-pdf-preview/technical-pdf-preview.component';
import { ParticipationRequestComponent } from './participation-request.component';

const url = '/api/v1.0/private/me/certificate-requests';
const csrf = '/api/v1.0/auth/csrf';
const issued: InternalRequestResponseDTO = {
  requestId: 10000, participationId: 8104, status: 'EMITIDA', requestedAt: '2026-12-05T07:00:00-05:00',
  certificate: { certificateId: 10000, identifier: 'SYNTHETIC-LAB-10000', issuedAt: '2026-12-05T07:00:01-05:00' },
};

describe('ParticipationRequestComponent in the unified synthetic demo', () => {
  let fixture: ComponentFixture<ParticipationRequestComponent>;
  let http: HttpTestingController;
  let session: BehaviorSubject<SessionPermissions | null>;
  let auth: { sessionPermissions$: typeof session; isLocalMode: () => boolean; hasPermission: () => boolean;
    expireLocalSession: jasmine.Spy; revokeLocalPermission: jasmine.Spy };
  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({
      revision: 1, permissions: [CREATE_OWN_INTERNAL_REQUEST, VIEW_OWN_INTERNAL_REQUESTS],
    });
    auth = { sessionPermissions$: session, isLocalMode: () => true,
      hasPermission: () => true, expireLocalSession: jasmine.createSpy(), revokeLocalPermission: jasmine.createSpy() };
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [{ provide: AuthService, useValue: auth }, { provide: TECHNICAL_PDF_PREVIEW, useValue: true }],
    });
  });
  afterEach(() => { fixture?.destroy(); http.verify(); });

  function mount(items: InternalRequestResponseDTO[] = []) {
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ParticipationRequestComponent);
    fixture.componentRef.setInput('participationId', 8104);
    fixture.componentRef.setInput('session', session.value);
    fixture.detectChanges();
    http.expectOne(req => req.url === url && req.method === 'GET').flush({
      items, page: 0, size: 1, totalElements: items.length, totalPages: items.length,
    });
    fixture.detectChanges();
    return fixture.componentInstance;
  }
  function send() {
    fixture.componentInstance.beginConfirmation();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('¿Confirmas la generación');
    fixture.componentInstance.register();
    http.expectOne(csrf).flush({ headerName: 'X-XSRF-TOKEN', token: 'synthetic-csrf' });
    return http.expectOne({ url, method: 'POST' });
  }

  it('requires confirmation and blocks a second click while registration is pending', () => {
    const component = mount();
    component.register();
    http.expectNone(csrf);
    const request = send();
    component.register();
    component.beginConfirmation();
    http.expectNone(csrf);
    expect(request.request.body).toEqual({ participationId: 8104 });
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('synthetic-csrf');
    request.flush(issued, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect(component.sending()).toBeFalse();
    expect(fixture.nativeElement.textContent).toContain('Certificado emitido');
    expect(fixture.nativeElement.textContent).not.toMatch(/Laboratorio|H2|SIMULADA|reglas institucionales/);
    expect(fixture.nativeElement.textContent).toContain('SYNTHETIC-LAB-10000');
    expect(fixture.debugElement.query(By.directive(TechnicalPdfPreviewComponent))).not.toBeNull();
  });

  it('offers the existing Blob download for the backend request id without another business POST', async () => {
    mount();
    send().flush(issued, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    spyOn(URL, 'createObjectURL').and.returnValue('blob:synthetic');
    const revoke = spyOn(URL, 'revokeObjectURL');
    spyOn(Blob.prototype, 'text').and.resolveTo('%PDF-');
    const click = spyOn(HTMLAnchorElement.prototype, 'click');
    const pdf = fixture.debugElement.query(By.directive(TechnicalPdfPreviewComponent))
      .componentInstance as TechnicalPdfPreviewComponent;
    pdf.download(); pdf.download();
    http.expectOne({ url: `${url}/10000/technical-preview.pdf`, method: 'GET' }).flush(
      new Blob(['%PDF-synthetic'], { type: 'application/pdf' }), { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
    expect(click).toHaveBeenCalledTimes(1);
    fixture.destroy();
    expect(revoke).toHaveBeenCalledWith('blob:synthetic');
  });

  it('keeps the negative scenario registered without a download action', () => {
    const component = mount();
    send().flush({ ...issued, status: 'REGISTRADA', certificate: null }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect(component.request()?.status).toBe('REGISTRADA');
    expect(fixture.nativeElement.textContent).toContain('Certificado emitido correctamente.');
    expect(fixture.debugElement.query(By.directive(TechnicalPdfPreviewComponent))).toBeNull();
  });

  it('recovers the existing request on reload without registering again', () => {
    const component = mount([issued]);
    component.beginConfirmation(); component.register();
    http.expectNone(csrf);
    expect(component.request()).toEqual(issued);
    expect(fixture.debugElement.query(By.directive(TechnicalPdfPreviewComponent))).not.toBeNull();
  });

  it('accepts an idempotent 200 and retains the same backend certificate', () => {
    const component = mount();
    send().flush(issued);
    expect(component.notice()).toBe('El certificado ya estaba generado para esta participación.');
    expect(component.request()?.certificate?.certificateId).toBe(10000);
  });

  it('does not retry automatically after an emission failure and permits a new explicit confirmation', () => {
    const component = mount();
    send().flush(null, { status: 503, statusText: 'Unavailable' });
    expect(component.request()).toBeNull();
    expect(component.error()).not.toBe('');
    http.expectNone(csrf);
    send().flush(issued, { status: 201, statusText: 'Created' });
    expect(component.request()?.requestId).toBe(10000);
  });

  it('cancels the in-flight registration when the session changes', () => {
    const component = mount();
    const pending = send();
    session.next(null);
    expect(pending.cancelled).toBeTrue();
    expect(component.sending()).toBeFalse();
    expect(component.request()).toBeNull();
  });

  it('keeps the normal feature-disabled view without simulated emission or PDF', () => {
    TestBed.overrideProvider(TECHNICAL_PDF_PREVIEW, { useValue: false });
    mount([issued]);
    expect(fixture.nativeElement.textContent).not.toContain('Laboratorio H2');
    expect(fixture.debugElement.query(By.directive(TechnicalPdfPreviewComponent))).toBeNull();
  });
});
