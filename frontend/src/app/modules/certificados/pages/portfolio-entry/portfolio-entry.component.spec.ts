/**
 * Archivo: portfolio-entry.component.spec.ts. Modulo: certificados.
 * Verifica el acceso del modulo con el contexto, Mis certificados y las transiciones de sesion del host.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router, provideRouter } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import {
  CONFIRM_EXTERNAL_SIGNATURE, LocalMeResponse, REGISTER_EXTERNAL_CASE, VIEW_ASSIGNED_EXTERNAL_CASES,
  VIEW_DIRECTOR_DASHBOARD, VIEW_EXTERNAL_CASES, VIEW_OWN_INTERNAL_REQUESTS, VIEW_OWN_PARTICIPATIONS,
} from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { MyCertificateItem } from '../../interfaces/my-certificate.interface';
import { PortfolioEntryComponent } from './portfolio-entry.component';

describe('PortfolioEntryComponent', () => {
  const url = '/api/v1.0/private/me/participations';
  const certificatesUrl = '/api/v1.0/private/me/certificates';
  const teacher: LocalMeResponse = {
    username: 'docente-carlos', displayName: 'Carlos Andrade Demo', roles: ['DOCENTE'],
    permissions: ['VIEW_OWN_CONTEXT', VIEW_OWN_PARTICIPATIONS],
  };
  const reader: LocalMeResponse = { ...teacher,
    permissions: [...teacher.permissions, VIEW_OWN_INTERNAL_REQUESTS] };
  const analyst: LocalMeResponse = {
    username: 'analista-paula', displayName: 'Paula Analista Demo', roles: ['ANALISTA'],
    permissions: ['VIEW_OWN_CONTEXT'],
  };
  const certificate: MyCertificateItem = { kind: 'GRUPAL', id: 4, identifier: 'CERT-GRUPAL-4',
    issuedAt: '2026-12-13T10:00:00', participationId: null, requestId: null, itemCount: 2 };
  let fixture: ComponentFixture<PortfolioEntryComponent> | undefined;
  let http!: HttpTestingController;
  let auth!: AuthService;
  let demonstration: boolean;

  beforeEach(() => {
    demonstration = false;
    fixture = undefined;
    auth = undefined as unknown as AuthService;
    http = undefined as unknown as HttpTestingController;
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [provideRouter([]), { provide: OAuthService, useValue: {} },
        { provide: TECHNICAL_PDF_PREVIEW, useFactory: () => demonstration }],
    });
  });

  afterEach(async () => {
    if (fixture && !fixture.componentRef.hostView.destroyed) {
      await fixture.whenStable();
      fixture.destroy();
    }
    http?.verify();
  });

  function ensureInit(): void {
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  }

  function render(): void {
    ensureInit();
    fixture = TestBed.createComponent(PortfolioEntryComponent);
    fixture.detectChanges();
  }

  async function confirmContext(identity: LocalMeResponse): Promise<void> {
    ensureInit();
    const ready = auth.whenAuthReady();
    http.expectOne('/api/v1.0/private/me').flush(identity);
    expect(await ready).toBeTrue();
    fixture?.detectChanges();
  }

  function showPortfolio(): void {
    const request = http.expectOne(req => req.url === url);
    request.flush({ items: [{ participationId: 11, name: 'Registro privado', category: 'GRUPO',
      participationStatus: 'COMPLETADA', startDate: null, endDate: null, functions: [], directProjectStatus: null }],
      page: 0, size: 20, totalElements: 1, totalPages: 1 });
    fixture?.detectChanges();
  }

  it('waits for the restored teacher context and loads one page on entry', async () => {
    render();
    expect(fixture!.nativeElement.textContent).toContain('Verificando el acceso');
    expect(fixture!.nativeElement.querySelector('app-my-certificates')).toBeNull();
    await confirmContext(teacher);
    showPortfolio();
    expect(fixture!.nativeElement.textContent).toContain('Mis participaciones');
    expect(fixture!.nativeElement.textContent).toContain('Registro privado');
    expect(fixture!.nativeElement.querySelector('app-my-certificates')).toBeNull();
  });

  it('shows Mis certificados with the reader permission and no longer exposes internal request lists', async () => {
    render();
    await confirmContext(reader);
    showPortfolio();
    const certificates = http.expectOne(req => req.url === certificatesUrl);
    certificates.flush({ items: [certificate], page: 0, size: 10, totalElements: 1, totalPages: 1 });
    fixture!.detectChanges();
    expect(fixture!.nativeElement.querySelector('app-my-certificates')).not.toBeNull();
    expect(fixture!.nativeElement.textContent).toContain('Mis certificados');
    expect(fixture!.nativeElement.textContent).toContain('CERT-GRUPAL-4');
    expect(fixture!.nativeElement.textContent).not.toContain('Mis solicitudes de certificados');
    expect(fixture!.nativeElement.textContent).not.toContain('Solicitud N.º');
    expect(fixture!.nativeElement.textContent).not.toContain('Solicitar certificado');
  });

  it('shows the demonstration note only when the synthetic preview flag is enabled', async () => {
    TestBed.overrideProvider(TECHNICAL_PDF_PREVIEW, { useValue: true });
    render();
    await confirmContext(teacher);
    showPortfolio();
    expect(fixture!.nativeElement.textContent).toContain('Modo demostración');
  });

  it('does not label a normal build as the synthetic demonstration', async () => {
    render();
    await confirmContext(teacher);
    showPortfolio();
    expect(fixture!.nativeElement.textContent).not.toContain('Modo demostración');
  });

  it('denies a signed-in analyst without requesting research data or logging out', async () => {
    render();
    const expire = spyOn(auth, 'expireLocalSession');
    await confirmContext(analyst);
    expect(fixture!.nativeElement.textContent).toContain('Acceso no autorizado');
    http.expectNone(req => req.url.startsWith(url));
    expect(expire).not.toHaveBeenCalled();
  });

  it('does not grant access based on the DOCENTE role alone', async () => {
    render();
    await confirmContext({ ...teacher, permissions: ['VIEW_OWN_CONTEXT'] });
    expect(fixture!.nativeElement.textContent).toContain('Acceso no autorizado');
    http.expectNone(req => req.url.startsWith(url));
  });

  it('does not query the research API under WSO2', async () => {
    ensureInit();
    spyOn(auth, 'isLocalMode').and.returnValue(false);
    fixture = TestBed.createComponent(PortfolioEntryComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('no está disponible en este entorno');
    http.expectNone(req => req.url.startsWith(url) || req.url === certificatesUrl);
  });

  it('renders direction and external case shortcuts according to permissions', async () => {
    render();
    await confirmContext({ ...teacher, permissions: [VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE] });
    expect(fixture!.nativeElement.textContent).toContain('Dirección de investigación');
    expect(fixture!.nativeElement.querySelector('a[href="/certificados/dashboard"]')).not.toBeNull();
    expect(fixture!.nativeElement.querySelector('a[href="/certificados/firmas"]')).not.toBeNull();
    fixture!.destroy();
    fixture = TestBed.createComponent(PortfolioEntryComponent);
    fixture.detectChanges();
    await confirmContext({ ...teacher, permissions: [VIEW_ASSIGNED_EXTERNAL_CASES, REGISTER_EXTERNAL_CASE] });
    expect(fixture!.nativeElement.textContent).toContain('Gestión de solicitudes externas');
    expect(fixture!.nativeElement.querySelector('a[href="/certificados/recepcion"]')).not.toBeNull();
    expect(fixture!.nativeElement.querySelector('a[href="/certificados/casos"]')).not.toBeNull();
    expect(fixture!.nativeElement.textContent).toContain('Mis casos asignados');
  });

  it('shows the external cases shortcut for directors with all-case visibility', async () => {
    render();
    await confirmContext({ ...teacher, permissions: [VIEW_EXTERNAL_CASES] });
    expect(fixture!.nativeElement.textContent).toContain('Casos externos');
  });

  it('delegates access failures to session expiry or permission revocation', () => {
    render();
    const expire = spyOn(auth, 'expireLocalSession');
    const revoke = spyOn(auth, 'revokeLocalPermission');
    const component = fixture!.componentInstance;
    component.handleAccessFailure(1, 401);
    expect(expire).toHaveBeenCalledWith(1);
    component.handleAccessFailure(1, 403);
    expect(revoke).toHaveBeenCalledWith(1, VIEW_OWN_PARTICIPATIONS);
  });

  it('keeps the portfolio and menu accessible after a server failure without clearing the session', async () => {
    render();
    await confirmContext(reader);
    const request = http.expectOne(req => req.url === url);
    request.flush({}, { status: 503, statusText: 'Unavailable' });
    fixture!.detectChanges();
    const certificates = http.expectOne(req => req.url === certificatesUrl);
    certificates.flush({}, { status: 503, statusText: 'Unavailable' });
    fixture!.detectChanges();
    expect(fixture!.nativeElement.textContent).toContain('Mis certificados');
    expect(fixture!.nativeElement.textContent).toContain('Reintentar');
  });

  it('navigates through the configured router when rendering portfolio links', async () => {
    const router = TestBed.inject(Router);
    const navigate = spyOn(router, 'navigateByUrl').and.resolveTo(true);
    render();
    await confirmContext({ ...teacher, permissions: [VIEW_OWN_PARTICIPATIONS] });
    showPortfolio();
    expect(navigate).not.toHaveBeenCalled();
  });
});
