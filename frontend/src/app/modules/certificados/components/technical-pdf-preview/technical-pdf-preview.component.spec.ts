/**
 * Archivo: technical-pdf-preview.component.spec.ts. Modulo: certificados.
 * Verifica descarga del Blob del certificado individual, errores, cancelacion y URLs temporales.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject } from 'rxjs';
import { SessionPermissions, VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { TechnicalPdfPreviewComponent } from './technical-pdf-preview.component';

const pdfUrl = '/api/v1.0/private/me/certificate-requests/9101/technical-preview.pdf';

describe('TechnicalPdfPreviewComponent', () => {
  let fixture: ComponentFixture<TechnicalPdfPreviewComponent>;
  let component: TechnicalPdfPreviewComponent;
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
    fixture = TestBed.createComponent(TechnicalPdfPreviewComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('revision', 1);
    fixture.componentRef.setInput('requestId', 9101);
    fixture.detectChanges();
  });

  afterEach(() => { fixture.destroy(); http.verify(); session.complete(); });

  function response(type = 'application/pdf', blob = new Blob(['%PDF-1.4\nsynthetic'], { type })) {
    const request = http.expectOne({ url: pdfUrl, method: 'GET' });
    expect(request.request.responseType).toBe('blob');
    expect(request.request.withCredentials).toBeTrue();
    request.flush(blob, { headers: { 'Content-Type': type } });
  }

  it('downloads a validated Blob with a local safe name and releases it on destruction', async () => {
    component.download();
    component.download();
    response();
    await fixture.whenStable();
    expect(created).toHaveBeenCalledTimes(1);
    expect(click).toHaveBeenCalledTimes(1);
    expect(downloadedName).toBe('vista-previa-tecnica-solicitud-9101.pdf');
    expect(component.downloaded()).toBeTrue();
    expect(component.busy()).toBeFalse();
    fixture.destroy();
    expect(revoked).toHaveBeenCalledWith('blob:synthetic-preview');
  });

  it('rejects non-PDF content, oversized files and corrupt signatures', async () => {
    component.download();
    response('text/html');
    await fixture.whenStable();
    expect(component.error()).toContain('No se pudo descargar');
    expect(created).not.toHaveBeenCalled();
    component.download();
    response('application/pdf', new Blob([new Uint8Array(1_048_577)], { type: 'application/pdf' }));
    await fixture.whenStable();
    text.and.resolveTo('HTML!');
    component.download();
    response();
    await fixture.whenStable();
    expect(created).not.toHaveBeenCalled();
    expect(component.downloaded()).toBeFalse();
  });

  it('requires the own-request permission and handles session expiry', () => {
    session.next({ revision: 1, permissions: [] });
    fixture.detectChanges();
    component.download();
    http.expectNone(pdfUrl);
    session.next({ revision: 1, permissions: [VIEW_OWN_INTERNAL_REQUESTS] });
    component.download();
    http.expectOne(pdfUrl).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(auth.expireLocalSession).toHaveBeenCalledWith(1);
  });
});
