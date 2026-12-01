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
import { MockMeResponse, VIEW_OWN_PARTICIPATIONS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { AppMenuComponent } from 'src/app/layout/app.menu.component';
import { CertificadosModule } from '../../certificados.module';
import { PortfolioEntryComponent } from './portfolio-entry.component';

describe('PortfolioEntryComponent', () => {
  const url = '/api/v1.0/private/me/participations';
  const teacher: MockMeResponse = {
    username: 'docente-carlos', displayName: 'Carlos Andrade Demo', roles: ['DOCENTE'],
    permissions: ['VIEW_OWN_CONTEXT', VIEW_OWN_PARTICIPATIONS],
  };
  const analyst: MockMeResponse = {
    username: 'analista-paula', displayName: 'Paula Analista Demo', roles: ['ANALISTA'],
    permissions: ['VIEW_OWN_CONTEXT'],
  };
  let fixture: ComponentFixture<PortfolioEntryComponent>;
  let http: HttpTestingController;
  let auth: AuthService;
  let navigate: jasmine.Spy;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [provideRouter([]), { provide: OAuthService, useValue: {} }],
    });
    auth = TestBed.inject(AuthService);
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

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
});
