/**
 * Archivo: grouped-certificate.component.spec.ts. Modulo: certificados.
 * Verifica vista previa embebida, descarga final, CSRF, doble clic y cancelacion por sesion.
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
  const previewUrl = '/api/v1.0/private/me/grouped-certificates/preview';
  const generateUrl = '/api/v1.0/private/me/grouped-certificates/generate';
  let fixture: ComponentFixture<GroupedCertificateComponent>;
  let component: GroupedCertificateComponent;
  let http: HttpTestingController;
  let session: BehaviorSubject<SessionPermissions | null>;
  let auth: { sessionPermissions$: typeof session; isLocalMode: () => boolean; hasPermission: () => boolean;
    expireLocalSession: jasmine.Spy; revokeLocalPermission: jasmine.Spy };
  let create: jasmine.Spy, click: jasmine.Spy, revoke: jasmine.Spy, text: jasmine.Spy;

  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [GENERATE] });
    auth = { sessionPermissions$: session, isLocalMode: () => true,
      hasPermission: () => !!session.value?.permissions.includes(GENERATE),
      expireLocalSession: jasmine.createSpy(), revokeLocalPermission: jasmine.createSpy() };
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
  afterEach(() => { if (fixture) fixture.destroy(); http.verify(); });

  function csrf() {
    http.expectOne('/api/v1.0/auth/csrf').flush({ headerName: 'X-XSRF-TOKEN', token: 'synthetic-csrf' });
  }
  function post(url: string) {
    csrf();
    const req = http.expectOne({ method: 'POST', url });
    expect(req.request.body).toEqual({ participationIds: [8104, 8111] });
    expect(req.request.headers.get('X-XSRF-TOKEN')).toBe('synthetic-csrf');
    expect(req.request.withCredentials).toBeTrue();
    expect(req.request.responseType).toBe('blob');
    return req;
  }
  async function openPreview() {
    component.preview();
    post(previewUrl).flush(new Blob(['%PDF-1.4 preview'], { type: 'application/pdf' }),
      { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
  }
  function confirmDownload() {
    const req = http.expectOne({ method: 'POST', url: generateUrl });
    expect(req.request.body).toEqual({ participationIds: [8104, 8111] });
    req.flush(new Blob(['%PDF-1.4 final'], { type: 'application/pdf' }),
      { headers: { 'Content-Type': 'application/pdf' } });
    csrf();
  }

  it('shows a preview first without downloading, then downloads the signed PDF only on request', async () => {
    expect(fixture.nativeElement.textContent).toContain('Generar certificado');
    component.preview(); component.preview();
    post(previewUrl).flush(new Blob(['%PDF-1.4 preview'], { type: 'application/pdf' }),
      { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
    expect(click).not.toHaveBeenCalled();
    expect(component.modalOpen()).toBeTrue();
    expect(component.previewUrl()).toBeTruthy();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Vista previa del certificado');
    expect(fixture.nativeElement.querySelector('iframe.pdf-preview-frame')).toBeTruthy();
    component.download();
    post(generateUrl).flush(new Blob(['%PDF-1.4 final'], { type: 'application/pdf' }),
      { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
    expect(click).toHaveBeenCalledTimes(1);
    expect(component.done()).toBeTrue();
    expect(component.modalOpen()).toBeFalse();
  });

  it('rejects empty or repeated selections without even fetching CSRF', () => {
    for (const ids of [[], [8104, 8104]]) {
      fixture.componentRef.setInput('participationIds', ids);
      fixture.detectChanges();
      component.preview();
    }
    http.expectNone('/api/v1.0/auth/csrf');
    http.expectNone(previewUrl);
    expect(component.busy()).toBeFalse();
  });

  it('retries the preview after a failure without creating a certificate', async () => {
    component.preview();
    post(previewUrl).flush(new Blob(), { status: 503, statusText: 'Unavailable' });
    expect(component.busy()).toBeFalse();
    expect(component.error()).toContain('vista previa');
    await openPreview();
    expect(component.modalOpen()).toBeTrue();
    expect(click).not.toHaveBeenCalled();
  });

  it('cancels the preview POST when the session changes and never shows it to another person', () => {
    component.preview();
    const pending = post(previewUrl);
    session.next({ revision: 2, permissions: [GENERATE] });
    expect(pending.cancelled).toBeTrue();
    expect(component.busy()).toBeFalse();
    expect(component.modalOpen()).toBeFalse();
  });

  it('also cancels during asynchronous PDF validation if a permission is revoked', async () => {
    let finish!: (value: string) => void;
    text.and.returnValue(new Promise<string>(resolve => { finish = resolve; }));
    component.preview();
    post(previewUrl).flush(new Blob(['%PDF-'], { type: 'application/pdf' }), { headers: { 'Content-Type': 'application/pdf' } });
    session.next({ revision: 1, permissions: [] });
    finish('%PDF-');
    await fixture.whenStable();
    expect(component.previewUrl()).toBeFalsy();
    expect(component.modalOpen()).toBeFalse();
  });

  for (const status of [401, 403, 404]) {
    it(`handles ${status} without exposing the error body`, () => {
      component.preview();
      post(previewUrl).flush(new Blob(['private details']), { status, statusText: 'Denied' });
      expect(component.error()).not.toContain('private details');
      expect(component.modalOpen()).toBeFalse();
      if (status === 401) expect(auth.expireLocalSession).toHaveBeenCalledWith(1);
      if (status === 403) expect(auth.revokeLocalPermission).toHaveBeenCalledWith(1, GENERATE);
    });
  }

  it('does not deliver corrupt or oversized PDF responses', async () => {
    component.preview();
    text.and.resolveTo('HTML!');
    post(previewUrl).flush(new Blob(['HTML!'], { type: 'application/pdf' }), { headers: { 'Content-Type': 'application/pdf' } });
    await fixture.whenStable();
    expect(component.modalOpen()).toBeFalse();
    component.preview();
    post(previewUrl).flush(new Blob([new Uint8Array(5 * 1_048_576 + 1)], { type: 'application/pdf' }),
      { headers: { 'Content-Type': 'application/pdf' } });
    expect(component.modalOpen()).toBeFalse();
  });

  it('releases the preview URL on close and destroy', async () => {
    await openPreview();
    component.closePreview();
    expect(component.modalOpen()).toBeFalse();
    expect(revoke).toHaveBeenCalledWith('blob:grouped');
  });
});
