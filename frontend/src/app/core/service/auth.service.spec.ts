/**
 * Archivo: auth.service.spec.ts. Modulo: certificados.
 * Verifica la sesion local por credenciales y su contrato HTTP sin backend real.
 */
import { HTTP_INTERCEPTORS } from '@angular/common/http';
import { HttpClientTestingModule, HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { firstValueFrom, take } from 'rxjs';
import { LocalMeResponse, VIEW_OWN_PARTICIPATIONS } from '../auth/auth.types';
import { ApiInterceptorService } from '../interceptor/api-interceptor.service';
import { AuthService } from './auth.service';

describe('AuthService (local)', () => {
  const meUrl = '/api/v1.0/private/me';
  const loginUrl = '/api/v1.0/auth/login';
  const passwordUrl = '/api/v1.0/auth/password';
  const sessionUrl = '/api/v1.0/auth/session';
  const csrfUrl = '/api/v1.0/auth/csrf';
  const identity: LocalMeResponse = {
    username: 'carlos.andrade',
    displayName: 'Carlos Alberto Andrade Vega',
    email: 'carlos.andrade@espe.edu.ec',
    roles: ['DOCENTE'],
    permissions: ['VIEW_OWN_CONTEXT', VIEW_OWN_PARTICIPATIONS],
    mustChangePassword: false,
  };

  let auth: AuthService;
  let http: HttpTestingController;
  let router: jasmine.SpyObj<Router>;
  let oauth: jasmine.SpyObj<OAuthService>;

  beforeEach(() => {
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    router.navigate.and.resolveTo(true);
    oauth = jasmine.createSpyObj<OAuthService>('OAuthService', ['configure', 'getAccessToken']);
    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
      providers: [
        { provide: Router, useValue: router },
        { provide: OAuthService, useValue: oauth },
        { provide: HTTP_INTERCEPTORS, useClass: ApiInterceptorService, multi: true },
      ],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function request(method: string, url: string): TestRequest {
    const req = http.expectOne({ method, url });
    expect(req.request.withCredentials).toBeTrue();
    expect(req.request.headers.has('Authorization')).toBeFalse();
    return req;
  }

  function csrf(token: string): void {
    request('GET', csrfUrl).flush({ headerName: 'X-XSRF-TOKEN', token });
  }

  async function restoreSession(): Promise<void> {
    const ready = auth.whenAuthReady();
    request('GET', meUrl).flush(identity);
    expect(await ready).toBeTrue();
  }

  it('checks the current session once while requests are pending', async () => {
    const ready = auth.whenAuthReady();
    expect(auth.whenAuthReady()).toBe(ready);
    expect(auth.isLoggedIn()).toBeFalse();
    request('GET', meUrl).flush(identity);
    expect(await ready).toBeTrue();
    expect(auth.globalUser?.nombres).toBe('Carlos Alberto Andrade Vega');
    expect(await firstValueFrom(auth.roles$)).toEqual(identity.roles);
    expect(await firstValueFrom(auth.permissions$)).toEqual(identity.permissions);
    expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeTrue();
    expect(auth.isPasswordChangeRequired()).toBeFalse();
    expect(oauth.configure).not.toHaveBeenCalled();
    expect(oauth.getAccessToken).not.toHaveBeenCalled();
  });

  it('does not authenticate when the backend returns 401 on reload', async () => {
    const ready = auth.whenAuthReady();
    request('GET', meUrl).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(await ready).toBeFalse();
    expect(auth.globalUser).toBeNull();
  });

  it('sends credentials and requests a new CSRF token before reading identity', async () => {
    const opened = firstValueFrom(auth.loginLocal('carlos.andrade', 'Demo123*'));
    csrf('antes');
    const login = request('POST', loginUrl);
    expect(login.request.body).toEqual({ username: 'carlos.andrade', password: 'Demo123*' });
    expect(login.request.headers.get('X-XSRF-TOKEN')).toBe('antes');
    login.flush(null, { status: 204, statusText: 'No Content' });
    csrf('despues');
    expect(auth.isLoggedIn()).toBeFalse();
    request('GET', meUrl).flush(identity);
    await opened;
    expect(auth.isLoggedIn()).toBeTrue();
    expect(await firstValueFrom(auth.roles$)).toEqual(identity.roles);
  });

  it('requests a change of password when the account requires it', async () => {
    const opened = firstValueFrom(auth.loginLocal('admin', 'Cambiar123*'));
    csrf('antes');
    request('POST', loginUrl).flush(null, { status: 204, statusText: 'No Content' });
    csrf('despues');
    request('GET', meUrl).flush({ ...identity, username: 'admin', roles: ['SUPERADMIN'],
      permissions: ['ADMIN_PANEL'], mustChangePassword: true });
    await opened;
    expect(auth.isLoggedIn()).toBeTrue();
    expect(auth.isPasswordChangeRequired()).toBeTrue();
  });

  it('changes the password and refreshes the local context', async () => {
    await restoreSession();
    const changed = firstValueFrom(auth.changePassword('Demo123*', 'NuevaClave2026*'));
    csrf('csrf-clave');
    const request$ = request('POST', passwordUrl);
    expect(request$.request.body).toEqual({ currentPassword: 'Demo123*', newPassword: 'NuevaClave2026*' });
    expect(request$.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-clave');
    request$.flush(null, { status: 204, statusText: 'No Content' });
    csrf('csrf-nuevo');
    request('GET', meUrl).flush({ ...identity, mustChangePassword: false });
    await changed;
    expect(auth.isPasswordChangeRequired()).toBeFalse();
  });

  it('uses a fresh CSRF token for logout and clears the view after confirmation', async () => {
    await restoreSession();
    auth.logout();
    auth.logout();
    csrf('cierre');
    const logout = request('DELETE', sessionUrl);
    expect(logout.request.headers.get('X-XSRF-TOKEN')).toBe('cierre');
    expect(auth.isLoggedIn()).toBeTrue();
    expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeFalse();
    logout.flush(null, { status: 204, statusText: 'No Content' });
    expect(auth.isLoggedIn()).toBeFalse();
    expect(auth.globalUser).toBeNull();
    expect(await firstValueFrom(auth.roles$)).toEqual([]);
    expect(await firstValueFrom(auth.permissions$)).toEqual([]);
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });

  it('does not restore stale context when a concurrent check finishes after logout', async () => {
    await restoreSession();
    const pendingCheck = auth.whenAuthReady();
    const pendingContext = request('GET', meUrl);
    auth.logout();
    csrf('cierre');
    request('DELETE', sessionUrl).flush(null, { status: 204, statusText: 'No Content' });
    pendingContext.flush(identity);
    expect(await pendingCheck).toBeFalse();
    expect(auth.globalUser).toBeNull();
  });

  it('reports rejected credentials without changing identity', async () => {
    const rejected = expectAsync(firstValueFrom(auth.loginLocal('carlos.andrade', 'mala')))
      .toBeRejectedWithError(/Usuario o contraseña incorrectos/);
    csrf('token');
    request('POST', loginUrl).flush({ summary: 'Autenticación', message: 'Usuario o contraseña incorrectos.', errors: [] },
      { status: 401, statusText: 'Unauthorized' });
    await rejected;
    expect(auth.isLoggedIn()).toBeFalse();
  });

  it('distinguishes an expired context from a rejected login', async () => {
    await restoreSession();
    const ready = auth.whenAuthReady();
    request('GET', meUrl).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(await ready).toBeFalse();
    expect(await firstValueFrom(auth.sessionError$)).toContain('caducado');
    expect(auth.globalUser).toBeNull();
  });

  it('shows a connection error if the backend cannot be reached', async () => {
    const ready = auth.whenAuthReady();
    request('GET', meUrl).error(new ProgressEvent('error'));
    expect(await ready).toBeFalse();
    expect(await firstValueFrom(auth.sessionError$)).toContain('conectar con el backend');
  });

  it('shows the unavailability of Oracle without granting a session', async () => {
    const ready = auth.whenAuthReady();
    request('GET', meUrl).flush(null, { status: 503, statusText: 'Service Unavailable' });
    expect(await ready).toBeFalse();
    expect(await firstValueFrom(auth.sessionError$)).toContain('Oracle no está disponible');
  });

  it('keeps the current view and reports a failed logout on 403', async () => {
    await restoreSession();
    auth.logout();
    csrf('cierre');
    request('DELETE', sessionUrl).flush(null, { status: 403, statusText: 'Forbidden' });
    expect(auth.isLoggedIn()).toBeTrue();
    expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeTrue();
    expect(await firstValueFrom(auth.sessionError$.pipe(take(1)))).toContain('No se confirmó el cierre');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('ignores authorization failures from a replaced identity', async () => {
    await restoreSession();
    const previous = (await firstValueFrom(auth.sessionPermissions$))!;
    const checking = auth.whenAuthReady();
    request('GET', meUrl).flush({ ...identity, username: 'lucia.salazar' });
    expect(await checking).toBeTrue();

    auth.expireLocalSession(previous.revision);
    auth.revokeLocalPermission(previous.revision, VIEW_OWN_PARTICIPATIONS);

    expect(auth.username).toBe('lucia.salazar');
    expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeTrue();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('preserves the session on 403 without reinstating a permission from a pending context check', async () => {
    await restoreSession();
    const previous = (await firstValueFrom(auth.sessionPermissions$))!;
    const checking = auth.whenAuthReady();
    const pendingContext = request('GET', meUrl);

    auth.revokeLocalPermission(previous.revision, VIEW_OWN_PARTICIPATIONS);
    pendingContext.flush(identity);
    expect(await checking).toBeTrue();
    expect(auth.username).toBe(identity.username);
    expect(await firstValueFrom(auth.permissions$)).toEqual(['VIEW_OWN_CONTEXT']);
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('expires only the current local session on 401, without calling the logout API', async () => {
    await restoreSession();
    const current = (await firstValueFrom(auth.sessionPermissions$))!;
    auth.expireLocalSession(current.revision);

    expect(auth.isLoggedIn()).toBeFalse();
    expect(auth.globalUser).toBeNull();
    expect(await firstValueFrom(auth.permissions$)).toEqual([]);
    expect(await firstValueFrom(auth.sessionError$)).toContain('caducado');
    expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
    http.expectNone(sessionUrl);
  });
});
