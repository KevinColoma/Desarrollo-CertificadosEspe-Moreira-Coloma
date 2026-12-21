/**
 * Archivo: portfolio-entry.component.spec.ts. Modulo: certificados.
 * Verifica el acceso del modulo con el contexto y las transiciones de sesion del host.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router, provideRouter } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { firstValueFrom } from 'rxjs';
import {
  CREATE_OWN_INTERNAL_REQUEST, MockMeResponse, VIEW_OWN_INTERNAL_REQUESTS, VIEW_OWN_PARTICIPATIONS,
} from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { AppMenuComponent } from 'src/app/layout/app.menu.component';
import { CertificadosModule } from '../../certificados.module';
import { InternalRequestResponseDTO } from '../../interfaces/internal-request-api.interface';
import { PortfolioEntryComponent } from './portfolio-entry.component';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';

describe('PortfolioEntryComponent', () => {
  const url = '/api/v1.0/private/me/participations';
  const requestUrl = '/api/v1.0/private/me/certificate-requests';
  const csrfUrl = '/api/v1.0/dev/mock/csrf';
  const teacher: MockMeResponse = {
    username: 'docente-carlos', displayName: 'Carlos Andrade Demo', roles: ['DOCENTE'],
    permissions: ['VIEW_OWN_CONTEXT', VIEW_OWN_PARTICIPATIONS],
  };
  const analyst: MockMeResponse = {
    username: 'analista-paula', displayName: 'Paula Analista Demo', roles: ['ANALISTA'],
    permissions: ['VIEW_OWN_CONTEXT'],
  };
  const reader = { ...teacher, permissions: [...teacher.permissions, VIEW_OWN_INTERNAL_REQUESTS] };
  const requester = { ...reader, permissions: [...reader.permissions, CREATE_OWN_INTERNAL_REQUEST] };
  const registered: InternalRequestResponseDTO = {
    requestId: 81, participationId: 11, status: 'REGISTRADA', requestedAt: '2025-02-11T10:00:00-05:00',
    certificate: null,
  };
  const issued: InternalRequestResponseDTO = {
    ...registered, status: 'EMITIDA',
    certificate: { certificateId: 91, identifier: 'SANDBOX-CERT-91', issuedAt: '2025-02-12T10:00:00-05:00' },
  };
  let fixture: ComponentFixture<PortfolioEntryComponent>;
  let http: HttpTestingController;
  let auth: AuthService;
  let navigate: jasmine.Spy;
  let demonstration: boolean;

  beforeEach(() => {
    demonstration = false;
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [provideRouter([]), { provide: OAuthService, useValue: {} },
        { provide: TECHNICAL_PDF_PREVIEW, useFactory: () => demonstration }],
    });
    auth = TestBed.inject(AuthService);
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(async () => {
    if (fixture && !fixture.componentRef.hostView.destroyed) {
      // Finalizar callbacks del dialogo NoopAnimations antes de destruir su inyector.
      await fixture.whenStable();
      fixture.destroy();
    }
    http.verify();
  });

  function render(): void {
    fixture = TestBed.createComponent(PortfolioEntryComponent);
    fixture.detectChanges();
  }

  async function confirmContext(identity: MockMeResponse): Promise<void> {
    const ready = auth.whenAuthReady();
    http.expectOne('/api/v1.0/private/me').flush(identity);
    expect(await ready).toBeTrue();
    fixture?.detectChanges();
  }

  function expectList() {
    return http.expectOne(req => req.url === url);
  }

  function showPrivateRow(): void {
    expectList().flush({
      items: [{
        participationId: 11, name: 'Registro privado', category: 'GRUPO',
        participationStatus: 'COMPLETADA', startDate: null, endDate: null, functions: [], directProjectStatus: null,
      }],
      page: 0, size: 20, totalElements: 1, totalPages: 1,
    });
    fixture.detectChanges();
  }

  function button(label: string): HTMLButtonElement | undefined {
    const host: HTMLElement = fixture.nativeElement;
    return Array.from(host.querySelectorAll('button')).find(candidate => candidate.textContent?.trim() === label);
  }

  function requestPage(items: InternalRequestResponseDTO[], page = 0, size = 1, total = items.length) {
    return { items, page, size, totalElements: total, totalPages: Math.ceil(total / size) };
  }

  async function openRequestDetail(identity: MockMeResponse, existing: InternalRequestResponseDTO[] = []): Promise<void> {
    render();
    await confirmContext(identity);
    showPrivateRow();
    fixture.nativeElement.querySelector('button[aria-label="Ver detalle de Registro privado"]').click();
    fixture.detectChanges();
    http.expectOne(`${url}/11`).flush({
      participationId: 11, name: 'Registro privado', category: 'PROYECTO', participationStatus: 'COMPLETADA',
      startDate: null, endDate: null, observation: null, functions: [], activity: null, relatedProjects: [],
      directProject: { code: 'SYN-1', status: 'EN_EJECUCION', startDate: null, endDate: null, settlementDate: null },
    });
    fixture.detectChanges();
    const lookup = http.expectOne(req => req.url === requestUrl && req.method === 'GET');
    expect(lookup.request.params.get('participationId')).toBe('11');
    expect(lookup.request.params.get('size')).toBe('1');
    lookup.flush(requestPage(existing));
    fixture.detectChanges();
  }

  function confirm(): void {
    button('Solicitar certificado')!.click();
    fixture.detectChanges();
    button('Confirmar solicitud')!.click();
    fixture.detectChanges();
  }

  function captureRegistration() {
    http.expectOne(csrfUrl).flush({ headerName: 'X-XSRF-TOKEN', token: 'synthetic-token' });
    const post = http.expectOne({ url: requestUrl, method: 'POST' });
    expect(post.request.body).toEqual({ participationId: 11 });
    expect(post.request.withCredentials).toBeTrue();
    expect(post.request.headers.keys()).toEqual(['X-XSRF-TOKEN']);
    expect(post.request.headers.get('X-XSRF-TOKEN')).toBe('synthetic-token');
    return post;
  }

  it('waits for the restored teacher context and loads just one page on entry', async () => {
    render();
    expect(fixture.nativeElement.textContent).toContain('Verificando el acceso');
    http.expectNone(req => req.url.startsWith(url));
    await confirmContext(teacher);
    showPrivateRow();

    expect(fixture.nativeElement.textContent).toContain('Mis participaciones');
    expect(fixture.nativeElement.textContent).toContain('Registro privado');
    const menu = new AppMenuComponent(auth);
    expect((await firstValueFrom(menu.appMenuItems$))[0].items?.[0].label).toBe('Mi portafolio');
    http.expectNone(req => req.url.startsWith(url));
  });

  it('identifies demonstration mode once, without technical banners or new permissions', async () => {
    demonstration = true;
    render();
    await confirmContext(teacher);
    showPrivateRow();
    const text = fixture.nativeElement.textContent;
    expect(text.match(/Modo demostración/g)?.length).toBe(1);
    expect(text).toContain('Documentos no oficiales');
    expect(text).not.toMatch(/Laboratorio H2|fixtures|SIMULADA/);
    expect(button('Solicitar certificado')).toBeUndefined();
  });

  it('does not label a normal build as the synthetic demonstration', async () => {
    render();
    await confirmContext(teacher);
    showPrivateRow();
    expect(fixture.nativeElement.textContent).not.toContain('Modo demostración');
  });

  it('denies a signed-in analyst without requesting research data or logging out', async () => {
    render();
    await confirmContext(analyst);

    expect(fixture.nativeElement.textContent).toContain('Acceso no autorizado');
    http.expectNone(req => req.url.startsWith(url));
    expect(auth.isLoggedIn()).toBeTrue();
    expect(auth.username).toBe(analyst.username);
    expect(await firstValueFrom(new AppMenuComponent(auth).appMenuItems$)).toEqual([]);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('does not grant access based on the DOCENTE role alone', async () => {
    render();
    await confirmContext({ ...teacher, permissions: ['VIEW_OWN_CONTEXT'] });
    expect(fixture.nativeElement.textContent).toContain('Acceso no autorizado');
    http.expectNone(req => req.url.startsWith(url));
  });

  it('does not query the research API under WSO2', async () => {
    await confirmContext(teacher);
    spyOn(auth, 'isMockMode').and.returnValue(false);
    render();
    expect(fixture.nativeElement.textContent).toContain('no está disponible en este entorno');
    expect(await firstValueFrom(new AppMenuComponent(auth).appMenuItems$)).toEqual([]);
    http.expectNone(req => req.url.startsWith(url));
  });

  it('removes the portfolio and menu on a bodyless 403 from the list but keeps the session', async () => {
    render();
    await confirmContext(teacher);
    expectList().flush(null, { status: 403, statusText: 'Forbidden' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Acceso no autorizado');
    expect(await firstValueFrom(new AppMenuComponent(auth).appMenuItems$)).toEqual([]);
    expect(auth.isLoggedIn()).toBeTrue();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('removes loaded private rows when the detail is forbidden', async () => {
    render();
    await confirmContext(teacher);
    showPrivateRow();
    fixture.nativeElement.querySelector('button[aria-label="Ver detalle de Registro privado"]').click();
    fixture.detectChanges();
    await fixture.whenStable();
    http.expectOne(`${url}/11`).flush(null, { status: 403, statusText: 'Forbidden' });
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('Acceso no autorizado');
    expect(fixture.nativeElement.textContent).not.toContain('Registro privado');
    expect(auth.isLoggedIn()).toBeTrue();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('expires the local session and redirects through the host on a 401', async () => {
    render();
    await confirmContext(teacher);
    expectList().flush(null, { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();
    expect(auth.globalUser).toBeNull();
    expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeFalse();
    expect(navigate).toHaveBeenCalledOnceWith(['/login']);
    http.expectNone('/api/v1.0/dev/mock/session');
  });

  it('cancels reads and replaces the view when a different teacher uses the same route', async () => {
    render();
    await confirmContext(teacher);
    const previous = expectList();
    await confirmContext({ ...teacher, username: 'docente-lucia' });
    expect(previous.cancelled).toBeTrue();
    showPrivateRow();
    expect(auth.username).toBe('docente-lucia');
  });

  it('shows an issued request without offering registration in the read-only environment', async () => {
    await openRequestDetail(reader, [issued]);
    expect(fixture.nativeElement.textContent).toContain('La recepción de nuevas solicitudes aún no está habilitada');
    expect(fixture.nativeElement.textContent).toContain('Solicitud N.º 81 · Emitida');
    expect(fixture.nativeElement.textContent).toContain('SANDBOX-CERT-91');
    expect(button('Solicitar certificado')).toBeUndefined();
    http.expectNone(req => req.method === 'POST' || req.url === csrfUrl);
  });

  it('keeps registration hidden even with an empty result when the permission is not granted', async () => {
    await openRequestDetail(reader);
    expect(button('Solicitar certificado')).toBeUndefined();
    expect(fixture.nativeElement.textContent).toContain('No hay una solicitud interna registrada');
    http.expectNone(req => req.method === 'POST' || req.url === csrfUrl);
  });

  it('paginates tracking under its own read permission without requiring portfolio or write access', async () => {
    render();
    await confirmContext({ ...teacher, permissions: [VIEW_OWN_INTERNAL_REQUESTS] });
    button('Ver solicitudes')!.click();
    fixture.detectChanges();
    http.expectOne(req => req.url === requestUrl && req.params.get('page') === '0')
      .flush(requestPage([issued], 0, 20, 21));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('SANDBOX-CERT-91');
    button('Siguiente')!.click();
    fixture.detectChanges();
    http.expectOne(req => req.url === requestUrl && req.params.get('page') === '1')
      .flush(requestPage([registered], 1, 20, 21));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Página 2 de 2');
    http.expectNone(req => req.url.startsWith(url) || req.method === 'POST');
  });

  it('cancels a confirmation, then submits once on double click and preserves the portfolio', async () => {
    await openRequestDetail(requester);
    button('Solicitar certificado')!.click();
    fixture.detectChanges();
    button('Cancelar')!.click();
    fixture.detectChanges();
    http.expectNone(req => req.method === 'POST' || req.url === csrfUrl);

    button('Solicitar certificado')!.click();
    fixture.detectChanges();
    const confirmation = button('Confirmar solicitud')!;
    confirmation.click();
    confirmation.click();
    fixture.detectChanges();
    const post = captureRegistration();
    expect(button('Solicitar certificado')?.disabled).toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('Enviando solicitud');
    expect(fixture.nativeElement.textContent).not.toContain('Solicitud registrada.');
    post.flush(registered, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Solicitud registrada.');
    expect(fixture.nativeElement.textContent).toContain('Solicitud N.º 81 · Registrada');
    button('Volver al listado')!.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Registro privado');
    http.expectNone(req => req.url.startsWith(url) || req.method === 'POST');
  });

  it('retries the exact participation after a lost response and displays a confirmed replay', async () => {
    await openRequestDetail(requester);
    confirm();
    captureRegistration().error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No se recibió la confirmación');
    expect(fixture.nativeElement.textContent).not.toContain('Solicitud registrada.');
    confirm();
    captureRegistration().flush(registered);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('La solicitud ya estaba registrada');
    expect(fixture.nativeElement.textContent).toContain('Solicitud N.º 81');
  });

  for (const [status, message] of [
    [403, 'No se pudo autorizar el registro'],
    [404, 'La participación ya no está disponible'],
    [409, 'Ya existe una solicitud por otra vía'],
    [503, 'El servicio de registro no está disponible'],
  ] as const) {
    it(`handles registration error ${status} without ending the session or clearing the portfolio`, async () => {
      await openRequestDetail(requester);
      confirm();
      captureRegistration().flush(null, { status, statusText: 'Request failed' });
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain(message);
      expect(auth.isLoggedIn()).toBeTrue();
      expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeTrue();
      expect(navigate).not.toHaveBeenCalled();
    });
  }

  it('expires the current session on a registration 401', async () => {
    await openRequestDetail(requester);
    confirm();
    captureRegistration().flush(null, { status: 401, statusText: 'Unauthorized' });
    fixture.detectChanges();
    expect(auth.isLoggedIn()).toBeFalse();
    expect(navigate).toHaveBeenCalledOnceWith(['/login']);
  });

  it('cancels a POST when the identity changes and does not show the old result', async () => {
    await openRequestDetail(requester);
    confirm();
    const post = captureRegistration();
    await confirmContext({ ...reader, username: 'docente-lucia' });
    expect(post.cancelled).toBeTrue();
    showPrivateRow();
    expect(fixture.nativeElement.textContent).not.toContain('Solicitud N.º 81');
    expect(auth.username).toBe('docente-lucia');
  });

  it('cancels the CSRF lookup before sending a POST if the identity changes first', async () => {
    await openRequestDetail(requester);
    confirm();
    const csrf = http.expectOne(csrfUrl);
    await confirmContext({ ...reader, username: 'docente-lucia' });
    expect(csrf.cancelled).toBeTrue();
    showPrivateRow();
    http.expectNone(req => req.method === 'POST');
  });
});
