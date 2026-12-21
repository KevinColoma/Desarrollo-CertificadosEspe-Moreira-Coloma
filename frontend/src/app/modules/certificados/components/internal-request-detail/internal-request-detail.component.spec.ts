/**
 * Archivo: internal-request-detail.component.spec.ts. Modulo: certificados.
 * Detalle y certificado sintetico existente por GET; privacidad, errores y cancelacion.
 * HttpTestingController reemplaza la API; no hay Oracle ni altas de solicitudes.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router, provideRouter } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { firstValueFrom } from 'rxjs';
import { By } from '@angular/platform-browser';
import { VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { InternalRequestResponseDTO } from '../../interfaces/internal-request-api.interface';
import { PortfolioEntryComponent } from '../../pages/portfolio-entry/portfolio-entry.component';
import { InternalRequestDetailComponent } from './internal-request-detail.component';
import { InternalRequestListComponent } from '../internal-request-list/internal-request-list.component';

const url = '/api/v1.0/private/me/certificate-requests';
// Mismos IDs/metadatos sinteticos del fixture H2 ya existente, sin ejecutarlo.
const issued: InternalRequestResponseDTO = {
  requestId: 9101, participationId: 8101, status: 'EMITIDA', requestedAt: '2026-01-02T10:00:00.123456-05:00',
  certificate: { certificateId: 9501, identifier: 'SYNTHETIC-6A-CERT', issuedAt: '2026-01-03T12:00:00-05:00' },
};
const registered: InternalRequestResponseDTO = {
  requestId: 9102, participationId: 8102, status: 'REGISTRADA', requestedAt: issued.requestedAt, certificate: null,
};
const reader = { username: 'fixture-one', displayName: 'Docente Uno', roles: ['DOCENTE'],
  permissions: ['VIEW_OWN_CONTEXT', VIEW_OWN_INTERNAL_REQUESTS] };

describe('InternalRequestDetailComponent', () => {
  let fixture: ComponentFixture<InternalRequestDetailComponent>;
  let http: HttpTestingController;
  let auth: AuthService;
  let navigate: jasmine.Spy;
  let revision: number;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [provideRouter([]), { provide: OAuthService, useValue: {} }],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const ready = auth.whenAuthReady();
    http.expectOne('/api/v1.0/private/me').flush(reader);
    await ready;
    revision = (await firstValueFrom(auth.sessionPermissions$))!.revision;
    fixture = TestBed.createComponent(InternalRequestDetailComponent);
    fixture.componentRef.setInput('revision', revision);
    fixture.detectChanges();
  });

  afterEach(async () => {
    fixture.componentRef.setInput('requestId', null);
    fixture.detectChanges();
    await fixture.whenStable();
    http.expectNone(req => req.method !== 'GET' || req.url === '/api/v1.0/dev/mock/csrf');
    http.verify();
  });

  function open(id = issued.requestId) {
    fixture.componentRef.setInput('requestId', id);
    fixture.detectChanges();
    const request = http.expectOne({ method: 'GET', url: `${url}/${id}` });
    expect(request.request.withCredentials).toBeTrue();
    expect(request.request.params.keys()).toEqual([]);
    expect(request.request.headers.has('X-Mock-User')).toBeFalse();
    return request;
  }
  const content = (): string => fixture.nativeElement.textContent;

  it('loads only on demand and shows existing certificate metadata without emission or PDF actions', () => {
    http.expectNone(req => req.url.startsWith(url));
    open().flush(issued);
    fixture.detectChanges();
    expect(content()).toContain('Solicitud N.º 9101');
    expect(content()).toContain('Emitida');
    expect(content()).toContain('8101');
    expect(content()).toContain('SYNTHETIC-6A-CERT');
    expect(content()).toContain('9501');
    expect(content()).toContain('03/01/2026 12:00:00-05:00');
    expect(content()).toContain('descarga PDF todavía no está habilitada');
    expect(fixture.nativeElement.querySelector('a[download]')).toBeNull();
    const buttons: HTMLButtonElement[] = Array.from(fixture.nativeElement.querySelectorAll('button'));
    expect(buttons.some(button => /Descargar|Emitir|Solicitar certificado/.test(button.textContent ?? ''))).toBeFalse();
  });

  it('keeps a registered request distinct from an issued certificate', () => {
    open(registered.requestId).flush(registered);
    fixture.detectChanges();
    expect(content()).toContain('Registrada');
    expect(content()).toContain('no tiene un certificado emitido');
    expect(fixture.nativeElement.querySelector('#issued-certificate-title')).toBeNull();
  });

  it('renders identifiers as plain text rather than HTML', () => {
    open().flush({ ...issued, certificate: { ...issued.certificate!, identifier: '<img src=x onerror=alert(1)>' } });
    fixture.detectChanges();
    expect(content()).toContain('<img src=x onerror=alert(1)>');
    expect(fixture.nativeElement.querySelector('.internal-request-detail img')).toBeNull();
  });

  it('shows a neutral non-retryable 404 without disclosing the backend error', () => {
    open().flush({ message: 'Another owner and private data' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(content()).toContain('Solicitud no disponible');
    expect(content()).not.toContain('Another owner');
    expect(content()).not.toContain('Reintentar detalle de solicitud');
  });

  it('retries only the same GET after a temporary failure', () => {
    open().flush(null, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();
    fixture.nativeElement.querySelector('button[label="Reintentar detalle de solicitud"]').click();
    http.expectOne({ method: 'GET', url: `${url}/${issued.requestId}` }).flush(issued);
    fixture.detectChanges();
    expect(content()).toContain('SYNTHETIC-6A-CERT');
  });

  it('cancels the previous GET on selection change and cancels on close', () => {
    const previous = open();
    const current = open(registered.requestId);
    expect(previous.cancelled).toBeTrue();
    fixture.componentInstance.close();
    fixture.detectChanges();
    expect(current.cancelled).toBeTrue();
  });

  it('does not display a response for a different selected request', () => {
    open().flush(registered);
    fixture.detectChanges();
    expect(content()).not.toContain('Solicitud N.º 9102');
    expect(content()).toContain('No se pudieron consultar');
  });

  it('expires a current session on 401 without sending a technical logout or business POST', () => {
    open().flush(null, { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();
    expect(auth.isLoggedIn()).toBeFalse();
    expect(navigate).toHaveBeenCalledOnceWith(['/login']);
    expect(content()).not.toContain('SYNTHETIC-6A-CERT');
  });

  it('revokes only the query permission on 403 without logging out', () => {
    open().flush(null, { status: 403, statusText: 'Forbidden' });
    fixture.detectChanges();
    expect(auth.isLoggedIn()).toBeTrue();
    expect(auth.hasPermission(VIEW_OWN_INTERNAL_REQUESTS)).toBeFalse();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('cancels a pending response and hides loaded data when the identity is replaced', async () => {
    const previous = open();
    const ready = auth.whenAuthReady();
    http.expectOne('/api/v1.0/private/me').flush({ ...reader, username: 'fixture-two' });
    await ready;
    fixture.detectChanges();
    expect(previous.cancelled).toBeTrue();
    expect(content()).not.toContain('SYNTHETIC-6A-CERT');
    expect(content()).toContain('sesión actual');
  });

  it('requires the explicit query permission rather than the DOCENTE role alone', () => {
    auth.revokeMockPermission(revision, VIEW_OWN_INTERNAL_REQUESTS);
    fixture.componentRef.setInput('requestId', issued.requestId);
    fixture.detectChanges();
    http.expectNone(`${url}/${issued.requestId}`);
    expect(content()).toContain('sesión actual');
  });

  it('does not call the local request API in WSO2 mode', () => {
    spyOn(auth, 'isMockMode').and.returnValue(false);
    fixture.componentRef.setInput('requestId', issued.requestId);
    fixture.detectChanges();
    http.expectNone(`${url}/${issued.requestId}`);
    expect(content()).toContain('sesión actual');
  });
});

describe('Read-only request list to detail', () => {
  let fixture: ComponentFixture<PortfolioEntryComponent>;
  let http: HttpTestingController;
  let auth: AuthService;
  const button = (label: string): HTMLButtonElement => Array.from(
    fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>,
  ).find(candidate => candidate.textContent?.trim() === label)!;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [provideRouter([]), { provide: OAuthService, useValue: {} }],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    const ready = auth.whenAuthReady();
    http.expectOne('/api/v1.0/private/me').flush(reader);
    await ready;
    fixture = TestBed.createComponent(PortfolioEntryComponent);
    fixture.detectChanges();
    button('Ver solicitudes').click();
    fixture.detectChanges();
    http.expectOne(req => req.url === url).flush({
      items: [issued, registered], page: 0, size: 20, totalElements: 2, totalPages: 1,
    });
    fixture.detectChanges();
  });

  afterEach(async () => {
    fixture.debugElement.query(By.directive(InternalRequestListComponent))
      .componentInstance.closeDetail();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.destroy();
    http.expectNone(req => req.method !== 'GET' || req.url === '/api/v1.0/dev/mock/csrf'
      || req.url === '/api/v1.0/private/me/participations');
    http.verify();
  });

  it('opens the existing detail endpoint and returns to the same list without reloading it', async () => {
    const trigger: HTMLButtonElement = fixture.nativeElement.querySelector('button[aria-label="Ver detalle de solicitud 9101"]');
    trigger.click();
    fixture.detectChanges();
    http.expectOne(`${url}/9101`).flush(issued);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('.internal-request-detail').textContent).toContain('SYNTHETIC-6A-CERT');
    button('Volver a solicitudes').click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('#internal-request-list').textContent).toContain('Solicitud N.º 9102');
    http.expectNone(req => req.url.startsWith(url));
    expect(document.activeElement).toBe(trigger);
  });

  it('removes the visible private detail when the host replaces the session context', async () => {
    fixture.nativeElement.querySelector('button[aria-label="Ver detalle de solicitud 9101"]').click();
    fixture.detectChanges();
    http.expectOne(`${url}/9101`).flush(issued);
    fixture.detectChanges();
    const ready = auth.whenAuthReady();
    http.expectOne('/api/v1.0/private/me').flush({ ...reader, username: 'fixture-two' });
    await ready;
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.internal-request-detail')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('SYNTHETIC-6A-CERT');
  });

  it('queries issued certificates on the server and preserves the filter during pagination', () => {
    button('Ver certificados emitidos').click();
    fixture.detectChanges();
    const filtered = http.expectOne(req => req.url === url && req.params.get('issuedOnly') === 'true');
    expect(filtered.request.withCredentials).toBeTrue();
    expect(filtered.request.params.get('page')).toBe('0');
    expect(filtered.request.params.has('personId')).toBeFalse();
    filtered.flush({ items: [issued], page: 0, size: 20, totalElements: 21, totalPages: 2 });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Mis certificados emitidos');
    expect(fixture.nativeElement.querySelector('#internal-request-list').textContent).not.toContain('Solicitud N.º 9102');
    button('Siguiente').click();
    fixture.detectChanges();
    http.expectOne(req => req.url === url && req.params.get('issuedOnly') === 'true' && req.params.get('page') === '1')
      .flush({ items: [], page: 1, size: 20, totalElements: 21, totalPages: 2 });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No tienes certificados emitidos en esta página');
  });

  it('cancels an issued-only query when returning to all requests and resets the page', () => {
    button('Ver certificados emitidos').click();
    fixture.detectChanges();
    const previous = http.expectOne(req => req.url === url && req.params.get('issuedOnly') === 'true');
    button('Ver todas las solicitudes').click();
    fixture.detectChanges();
    expect(previous.cancelled).toBeTrue();
    const all = http.expectOne(req => req.url === url && !req.params.has('issuedOnly'));
    expect(all.request.params.get('page')).toBe('0');
    all.flush({ items: [registered], page: 0, size: 20, totalElements: 1, totalPages: 1 });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Solicitud N.º 9102');
  });

  it('keeps the issued-only view when opening and closing an existing certificate detail', async () => {
    button('Ver certificados emitidos').click();
    fixture.detectChanges();
    http.expectOne(req => req.url === url && req.params.get('issuedOnly') === 'true')
      .flush({ items: [issued], page: 0, size: 20, totalElements: 1, totalPages: 1 });
    fixture.detectChanges();
    fixture.nativeElement.querySelector('button[aria-label="Ver detalle de solicitud 9101"]').click();
    fixture.detectChanges();
    http.expectOne(`${url}/9101`).flush(issued);
    fixture.detectChanges();
    await fixture.whenStable();
    button('Volver a solicitudes').click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('#internal-requests-title').textContent).toContain('Mis certificados emitidos');
    http.expectNone(req => req.url.startsWith(url));
  });

  it('retries an issued-only GET without losing the filter or sending any mutation', () => {
    button('Ver certificados emitidos').click();
    fixture.detectChanges();
    http.expectOne(req => req.url === url && req.params.get('issuedOnly') === 'true')
      .flush(null, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();
    button('Reintentar consulta').click();
    fixture.detectChanges();
    http.expectOne(req => req.url === url && req.params.get('issuedOnly') === 'true')
      .flush({ items: [issued], page: 0, size: 20, totalElements: 1, totalPages: 1 });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('SYNTHETIC-6A-CERT');
  });

  it('does not reopen the dialog until the previous PrimeNG hide has completed', () => {
    const list = fixture.debugElement.query(By.directive(InternalRequestListComponent))
      .componentInstance as InternalRequestListComponent;
    const trigger: HTMLButtonElement = fixture.nativeElement.querySelector('button[aria-label="Ver detalle de solicitud 9101"]');
    list.openDetail(9101, trigger);
    list.closeDetail();
    expect(list.detailClosing()).toBeTrue();
    list.openDetail(9102, trigger);
    expect(list.selectedId).toBeNull();
    list.restoreFocus();
    list.openDetail(9102, trigger);
    expect(list.selectedId).toBe(9102);
    // No renderizar esta seleccion: la prueba verifica el interbloqueo, sin otro GET.
    list.closeDetail();
    list.restoreFocus();
  });
});
