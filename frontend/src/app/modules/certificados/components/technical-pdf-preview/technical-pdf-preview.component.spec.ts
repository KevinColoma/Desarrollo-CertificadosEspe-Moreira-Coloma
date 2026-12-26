/**
 * Archivo: technical-pdf-preview.component.spec.ts. Modulo: certificados.
 * Verifica integracion del detalle/Blob, errores, cancelacion y liberacion de URLs.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject } from 'rxjs';
import { SessionPermissions, VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { InternalRequestDetailComponent } from '../internal-request-detail/internal-request-detail.component';
import { TechnicalPdfPreviewComponent } from './technical-pdf-preview.component';

const url = '/api/v1.0/private/me/certificate-requests/9101';
const pdfUrl = `${url}/technical-preview.pdf`;
const issued = {
  requestId: 9101, participationId: 8101, status: 'EMITIDA', requestedAt: '2026-01-02T10:00:00.123456-05:00',
  certificate: { certificateId: 9501, identifier: 'SYNTHETIC-6A-CERT', issuedAt: '2026-01-03T12:00:00-05:00' },
};

describe('TechnicalPdfPreviewComponent in the existing request detail', () => {
  let fixture: ComponentFixture<InternalRequestDetailComponent>;
  let http: HttpTestingController;
  let session: BehaviorSubject<SessionPermissions | null>;
  let auth: { sessionPermissions$: typeof session; isLocalMode: () => boolean; hasPermission: () => boolean;
    expireLocalSession: jasmine.Spy; revokeLocalPermission: jasmine.Spy };
  let click: jasmine.Spy, created: jasmine.Spy, revoked: jasmine.Spy, text: jasmine.Spy;
  let downloadedName: string;

  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({
      revision: 1, permissions: [VIEW_OWN_INTERNAL_REQUESTS],
    });
    auth = { sessionPermissions$: session, isLocalMode: () => true,
      hasPermission: () => !!session.value?.permissions.includes(VIEW_OWN_INTERNAL_REQUESTS),
      expireLocalSession: jasmine.createSpy(), revokeLocalPermission: jasmine.createSpy() };
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [{ provide: AuthService, useValue: auth }, { provide: TECHNICAL_PDF_PREVIEW, useValue: true }],
    });
    http = TestBed.inject(HttpTestingController);
    created = spyOn(URL, 'createObjectURL').and.returnValue('blob:synthetic-preview');
    revoked = spyOn(URL, 'revokeObjectURL');
    text = spyOn(Blob.prototype, 'text').and.resolveTo('%PDF-');
    click = spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function(this: HTMLAnchorElement) {
      downloadedName = this.download;
    });
    fixture = TestBed.createComponent(InternalRequestDetailComponent);
    fixture.componentRef.setInput('revision', 1);
    fixture.componentRef.setInput('requestId', 9101);
    fixture.detectChanges();
  });

  afterEach(async () => {
    if (!fixture.componentRef.hostView.destroyed) {
      fixture.componentRef.setInput('requestId', null);
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.destroy();
    }
    http.verify();
  });

  function open() {
    http.expectOne(url).flush(issued);
    fixture.detectChanges();
    return fixture.debugElement.query(By.directive(TechnicalPdfPreviewComponent))
      .componentInstance as TechnicalPdfPreviewComponent;
  }
  function response(type = 'application/pdf', blob = new Blob(['%PDF-1.4\nsynthetic'], { type })) {
    const request = http.expectOne({ url: pdfUrl, method: 'GET' });
    expect(request.request.responseType).toBe('blob');
    expect(request.request.withCredentials).toBeTrue();
    expect(request.request.params.keys()).toEqual([]);
    request.flush(blob, { headers: { 'Content-Type': type,
      'Content-Disposition': 'attachment; filename="../../untrusted.pdf"' } });
  }

  it('downloads a validated Blob with a local safe name and releases it on destruction', async () => {
    const preview = open();
    preview.download();
    preview.download(); // Solo un GET, aunque haya doble clic.
    response();
    await fixture.whenStable();
    expect(created).toHaveBeenCalledTimes(1);
    expect(click).toHaveBeenCalledTimes(1);
    expect(downloadedName).toBe('vista-previa-tecnica-solicitud-9101.pdf');
    expect(preview.downloaded()).toBeTrue();
    expect(preview.busy()).toBeFalse();
    expect(document.querySelector('a[download]')).toBeNull();
    fixture.destroy();
    expect(revoked).toHaveBeenCalledWith('blob:synthetic-preview');
  });

  it('does not render the action for a registered request', () => {
    http.expectOne(url).flush({ ...issued, status: 'REGISTRADA', certificate: null });
    fixture.detectChanges();
    expect(fixture.debugElement.query(By.directive(TechnicalPdfPreviewComponent))).toBeNull();
    http.expectNone(pdfUrl);
  });

  for (const type of ['text/html', 'application/json']) {
    it(`rejects a ${type} error document instead of downloading it`, async () => {
      const preview = open();
      preview.download();
      response(type);
      await fixture.whenStable();
      expect(created).not.toHaveBeenCalled();
      expect(click).not.toHaveBeenCalled();
      expect(preview.error()).toContain('No se pudo descargar');
    });
  }

  it('rejects oversized or corrupt PDFs', async () => {
    const preview = open();
    preview.download();
    response('application/pdf', new Blob([new Uint8Array(1_048_577)], { type: 'application/pdf' }));
    await fixture.whenStable();
    expect(created).not.toHaveBeenCalled();
    text.and.resolveTo('HTML!');
    preview.download();
    response();
    await fixture.whenStable();
    expect(created).not.toHaveBeenCalled();
    expect(preview.downloaded()).toBeFalse();
  });

  it('cancels the GET on close without downloading a stale document', () => {
    const preview = open();
    preview.download();
    const pending = http.expectOne(pdfUrl);
    fixture.componentRef.setInput('requestId', null);
    fixture.detectChanges();
    expect(pending.cancelled).toBeTrue();
    expect(created).not.toHaveBeenCalled();
  });

  it('cancels the GET on session replacement and never downloads for the previous user', () => {
    const preview = open();
    preview.download();
    const pending = http.expectOne(pdfUrl);
    session.next({ revision: 2, permissions: [VIEW_OWN_INTERNAL_REQUESTS] });
    fixture.detectChanges();
    expect(pending.cancelled).toBeTrue();
    expect(created).not.toHaveBeenCalled();
  });

  for (const status of [401, 403, 404, 503]) {
    it(`handles HTTP ${status} without exposing or saving its body`, () => {
      const preview = open();
      preview.download();
      http.expectOne(pdfUrl).flush(new Blob(['private backend details']), { status, statusText: 'Denied' });
      fixture.detectChanges();
      expect(created).not.toHaveBeenCalled();
      expect(preview.error()).not.toContain('private backend');
      if (status === 401) expect(auth.expireLocalSession).toHaveBeenCalledWith(1);
      if (status === 403) expect(auth.revokeLocalPermission).toHaveBeenCalledWith(1, VIEW_OWN_INTERNAL_REQUESTS);
    });
  }
});
