/**
 * Archivo: grouped-certificate.component.spec.ts. Modulo: certificados.
 * Verifica seleccion directa, CSRF, doble clic, reintento y cancelacion por sesion.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject } from 'rxjs';
import { GENERATE_OWN_GROUPED_CERTIFICATE as GENERATE, SessionPermissions } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { GroupedCertificateComponent } from './grouped-certificate.component';

describe('GroupedCertificateComponent', () => {
  const url = '/api/v1.0/private/me/grouped-certificates/generate';
  let fixture: ComponentFixture<GroupedCertificateComponent>;
  let component: GroupedCertificateComponent;
  let http: HttpTestingController;
  let session: BehaviorSubject<SessionPermissions | null>;
  let auth: { sessionPermissions$: typeof session; isMockMode: () => boolean; hasPermission: () => boolean;
    expireMockSession: jasmine.Spy; revokeMockPermission: jasmine.Spy };
  let create: jasmine.Spy, click: jasmine.Spy, revoke: jasmine.Spy, text: jasmine.Spy;

  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [GENERATE] });
    auth = { sessionPermissions$: session, isMockMode: () => true,
      hasPermission: () => !!session.value?.permissions.includes(GENERATE),
      expireMockSession: jasmine.createSpy(), revokeMockPermission: jasmine.createSpy() };
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [{ provide: AuthService, useValue: auth }, { provide: TECHNICAL_PDF_PREVIEW, useValue: true }],
    });
    http = TestBed.inject(HttpTestingController);
    create = spyOn(URL, 'createObjectURL').and.returnValue('blob:grouped');
    revoke = spyOn(URL, 'revokeObjectURL');
    click = spyOn(HTMLAnchorElement.prototype, 'click');
    text = spyOn(Blob.prototype, 'text').and.resolveTo('%PDF-');
    fixture = TestBed.createComponent(GroupedCertificateComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('revision', 1);
    fixture.componentRef.setInput('participationIds', [8111, 8104]);
    fixture.detectChanges();
  });
  afterEach(() => { fixture.destroy(); http.verify(); });

  function csrf() {
    http.expectOne('/api/v1.0/dev/mock/csrf').flush({ headerName: 'X-XSRF-TOKEN', token: 'synthetic-csrf' });
  }
  function post() {
    csrf();
    const req = http.expectOne({ method: 'POST', url });
    expect(req.request.body).toEqual({ participationIds: [8104, 8111] });
    expect(req.request.headers.get('X-XSRF-TOKEN')).toBe('synthetic-csrf');
    expect(req.request.withCredentials).toBeTrue();
    expect(req.request.responseType).toBe('blob');
    return req;
  }

  it('uses Generar certificado, sends only sorted IDs once and obtains one PDF on double click', async () => {
    expect(fixture.nativeElement.textContent).toContain('Generar certificado');
    expect(fixture.nativeElement.textContent).not.toMatch(/Solicitar certificado|Descargar PDF/);
    component.generate(); component.generate();
    post().flush(new Blob(['%PDF-1.4 synthetic'], { type: 'application/pdf' }),
      { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
    expect(click).toHaveBeenCalledTimes(1);
    expect(create).toHaveBeenCalledTimes(1);
    expect(component.done()).toBeTrue();
    fixture.destroy();
    expect(revoke).toHaveBeenCalledWith('blob:grouped');
  });

  it('rejects empty or repeated selections without even fetching CSRF', () => {
    for (const ids of [[], [8104, 8104]]) {
      fixture.componentRef.setInput('participationIds', ids);
      fixture.detectChanges();
      component.generate();
    }
    http.expectNone('/api/v1.0/dev/mock/csrf');
    http.expectNone(url);
    expect(component.busy()).toBeFalse();
  });

  it('retries the same selection after a failure without an intermediate request workflow', async () => {
    component.generate();
    post().flush(new Blob(), { status: 503, statusText: 'Unavailable' });
    expect(component.busy()).toBeFalse();
    expect(component.error()).toContain('sin duplicarlo');
    component.generate();
    post().flush(new Blob(['%PDF-'], { type: 'application/pdf' }), { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
    expect(click).toHaveBeenCalledTimes(1);
    http.expectNone('/api/v1.0/private/me/certificate-requests');
  });

  it('cancels the POST when the session changes and never delivers its result to another person', () => {
    component.generate();
    const pending = post();
    session.next({ revision: 2, permissions: [GENERATE] });
    expect(pending.cancelled).toBeTrue();
    expect(component.busy()).toBeFalse();
    expect(create).not.toHaveBeenCalled();
  });

  it('also cancels during asynchronous PDF validation if a permission is revoked', async () => {
    let finish!: (value: string) => void;
    text.and.returnValue(new Promise<string>(resolve => { finish = resolve; }));
    component.generate();
    post().flush(new Blob(['%PDF-'], { type: 'application/pdf' }), { headers: { 'Content-Type': 'application/pdf' } });
    session.next({ revision: 1, permissions: [] });
    finish('%PDF-');
    await fixture.whenStable();
    expect(create).not.toHaveBeenCalled();
  });

  for (const status of [401, 403, 404]) {
    it(`handles ${status} without exposing the error body`, () => {
      component.generate();
      post().flush(new Blob(['private details']), { status, statusText: 'Denied' });
      expect(component.error()).not.toContain('private details');
      expect(create).not.toHaveBeenCalled();
      if (status === 401) expect(auth.expireMockSession).toHaveBeenCalledWith(1);
      if (status === 403) expect(auth.revokeMockPermission).toHaveBeenCalledWith(1, GENERATE);
    });
  }

  it('does not deliver corrupt or oversized PDF responses', async () => {
    component.generate();
    text.and.resolveTo('HTML!');
    post().flush(new Blob(['HTML!'], { type: 'application/pdf' }), { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
    expect(create).not.toHaveBeenCalled();
    component.generate();
    post().flush(new Blob([new Uint8Array(5 * 1_048_576 + 1)], { type: 'application/pdf' }),
      { headers: { 'Content-Type': 'application/pdf' } });
    expect(create).not.toHaveBeenCalled();
  });
});
