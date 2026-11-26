/**
 * Archivo: auth.guard.spec.ts. Modulo: certificados.
 * Prueba el acceso a rutas mock y la decision del adaptador WSO2.
 */
import { Router, UrlTree } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { AuthService } from '../service/auth.service';
import { AuthGuard } from './auth.guard';

describe('AuthGuard', () => {
  let auth: jasmine.SpyObj<AuthService>;
  let router: jasmine.SpyObj<Router>;
  let oauth: jasmine.SpyObj<OAuthService>;
  let guard: AuthGuard;
  const login = new UrlTree();

  beforeEach(() => {
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['isMockMode', 'whenAuthReady']);
    auth.isMockMode.and.returnValue(true);
    router = jasmine.createSpyObj<Router>('Router', ['parseUrl']);
    router.parseUrl.and.returnValue(login);
    oauth = jasmine.createSpyObj<OAuthService>('OAuthService', ['hasValidAccessToken', 'initImplicitFlow']);
    guard = new AuthGuard(auth, oauth, router);
  });

  it('waits for the backend before allowing an authenticated route', async () => {
    let answer: (valid: boolean) => void;
    auth.whenAuthReady.and.returnValue(new Promise<boolean>((resolve) => answer = resolve));
    const result = guard.canActivate();
    expect(result instanceof Promise).toBeTrue();
    expect(router.parseUrl).not.toHaveBeenCalled();
    answer(true);
    expect(await result).toBeTrue();
  });

  it('returns the login UrlTree when the mock session is absent', async () => {
    auth.whenAuthReady.and.resolveTo(false);
    expect(await guard.canActivate()).toBe(login);
    expect(router.parseUrl).toHaveBeenCalledWith('/login');
    expect(oauth.initImplicitFlow).not.toHaveBeenCalled();
  });

  it('honors a valid WSO2 access token when running in WSO2 mode', async () => {
    auth.isMockMode.and.returnValue(false);
    auth.whenAuthReady.and.resolveTo(false);
    oauth.hasValidAccessToken.and.returnValue(true);
    expect(await guard.canActivate()).toBeTrue();
    expect(oauth.initImplicitFlow).not.toHaveBeenCalled();
  });
});
