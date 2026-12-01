/**
 * Archivo: auth.service.spec.ts. Modulo: certificados.
 * Verifica la sesion mock y el contrato HTTP sin conectarse a Oracle.
 */
import { HTTP_INTERCEPTORS } from '@angular/common/http';
import { HttpClientTestingModule, HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { firstValueFrom, take } from 'rxjs';
import { MockMeResponse, VIEW_OWN_PARTICIPATIONS } from '../auth/auth.types';
import { ApiInterceptorService } from '../interceptor/api-interceptor.service';
import { AuthService } from './auth.service';

describe('AuthService (mock)', () => {
  const meUrl = '/api/v1.0/private/me';
  const sessionUrl = '/api/v1.0/dev/mock/session';
  const csrfUrl = '/api/v1.0/dev/mock/csrf';
  const identity: MockMeResponse = {
    username: 'docente-carlos',
    displayName: 'Carlos Andrade Demo',
    roles: ['DOCENTE', 'SOLICITANTE'],
    permissions: ['VIEW_OWN_CONTEXT', VIEW_OWN_PARTICIPATIONS],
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
    spyOn(Storage.prototype, 'getItem');
    spyOn(Storage.prototype, 'setItem');
    spyOn(Storage.prototype, 'removeItem');
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function request(method: string, url: string): TestRequest {
    const req = http.expectOne({ method, url });
    expect(req.request.withCredentials).toBeTrue();
    expect(req.request.headers.has('X-Mock-Role')).toBeFalse();
    expect(req.request.headers.has('X-Mock-User')).toBeFalse();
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
    expect(auth.globalUser?.nombres).toBe('Carlos Andrade Demo');
    expect(await firstValueFrom(auth.roles$)).toEqual(identity.roles);
    expect(await firstValueFrom(auth.permissions$)).toEqual(identity.permissions);
    expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeTrue();
    expect(localStorage.removeItem).toHaveBeenCalledWith('sigi-certificados-mock-session');
    expect(localStorage.getItem).not.toHaveBeenCalled();
    expect(localStorage.setItem).not.toHaveBeenCalled();
    expect(oauth.configure).not.toHaveBeenCalled();
    expect(oauth.getAccessToken).not.toHaveBeenCalled();
  });

  it('does not authenticate when the backend returns 401 on reload', async () => {
    const ready = auth.whenAuthReady();
    request('GET', meUrl).flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(await ready).toBeFalse();
    expect(auth.globalUser).toBeNull();
  });

  it('uses only the alias, then requests a new CSRF token before reading identity', async () => {
    const opened = firstValueFrom(auth.loginMock('docente-carlos'));
    csrf('antes');
    const login = request('POST', sessionUrl);
    expect(login.request.body).toEqual({ alias: 'docente-carlos' });
    expect(login.request.headers.get('X-XSRF-TOKEN')).toBe('antes');
    login.flush(null, { status: 204, statusText: 'No Content' });
    csrf('despues');
    expect(auth.isLoggedIn()).toBeFalse();
    request('GET', meUrl).flush(identity);
    await opened;
    expect(auth.isLoggedIn()).toBeTrue();
    expect(await firstValueFrom(auth.roles$)).toEqual(identity.roles);
    expect(localStorage.setItem).not.toHaveBeenCalled();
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

  it('reports a rejected alias without changing identity', async () => {
    const rejected = expectAsync(firstValueFrom(auth.loginMock('docente-carlos')))
      .toBeRejectedWithError(/alias no está permitido/);
    csrf('token');
    request('POST', sessionUrl).flush(null, { status: 401, statusText: 'Unauthorized' });
    await rejected;
    expect(auth.isLoggedIn()).toBeFalse();
  });

  it('distinguishes an expired context from a rejected alias', async () => {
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
    request('GET', meUrl).flush({ ...identity, username: 'docente-lucia' });
    expect(await checking).toBeTrue();

    auth.expireMockSession(previous.revision);
    auth.revokeMockPermission(previous.revision, VIEW_OWN_PARTICIPATIONS);

    expect(auth.username).toBe('docente-lucia');
    expect(auth.hasPermission(VIEW_OWN_PARTICIPATIONS)).toBeTrue();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('preserves the session on 403 without reinstating a permission from a pending context check', async () => {
    await restoreSession();
    const previous = (await firstValueFrom(auth.sessionPermissions$))!;
    const checking = auth.whenAuthReady();
    const pendingContext = request('GET', meUrl);

    auth.revokeMockPermission(previous.revision, VIEW_OWN_PARTICIPATIONS);
    pendingContext.flush(identity);
    expect(await checking).toBeTrue();
    expect(auth.username).toBe(identity.username);
    expect(await firstValueFrom(auth.permissions$)).toEqual(['VIEW_OWN_CONTEXT']);
    expect(router.navigate).not.toHaveBeenCalled();
    expect(localStorage.setItem).not.toHaveBeenCalled();
  });

  it('expires only the current local session on 401, without calling the logout API', async () => {
    await restoreSession();
    const current = (await firstValueFrom(auth.sessionPermissions$))!;
    auth.expireMockSession(current.revision);

    expect(auth.isLoggedIn()).toBeFalse();
    expect(auth.globalUser).toBeNull();
    expect(await firstValueFrom(auth.permissions$)).toEqual([]);
    expect(await firstValueFrom(auth.sessionError$)).toContain('caducado');
    expect(router.navigate).toHaveBeenCalledOnceWith(['/login']);
    http.expectNone(sessionUrl);
  });
});
