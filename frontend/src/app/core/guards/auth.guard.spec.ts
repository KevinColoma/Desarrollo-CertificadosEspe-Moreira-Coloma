/**
 * Archivo: auth.guard.spec.ts. Modulo: certificados.
 * Prueba el acceso a rutas locales, el cambio obligatorio de clave y el adaptador WSO2.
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
  const changePassword = new UrlTree();

  beforeEach(() => {
    auth = jasmine.createSpyObj<AuthService>('AuthService',
      ['isLocalMode', 'whenAuthReady', 'isPasswordChangeRequired']);
    auth.isLocalMode.and.returnValue(true);
    auth.isPasswordChangeRequired.and.returnValue(false);
    router = jasmine.createSpyObj<Router>('Router', ['parseUrl']);
    router.parseUrl.and.callFake((url: string) => url === '/login' ? login : changePassword);
    oauth = jasmine.createSpyObj<OAuthService>('OAuthService', ['hasValidAccessToken', 'initImplicitFlow']);
    guard = new AuthGuard(auth, oauth, router);
  });

  it('waits for the backend before allowing an authenticated route', async () => {
    let answer: (valid: boolean) => void;
    auth.whenAuthReady.and.returnValue(new Promise<boolean>((resolve) => answer = resolve));
    const result = guard.canActivate(undefined, { url: '/certificados' } as never);
    expect(result instanceof Promise).toBeTrue();
    expect(router.parseUrl).not.toHaveBeenCalled();
    answer(true);
    expect(await result).toBeTrue();
  });

  it('returns the login UrlTree when the local session is absent', async () => {
    auth.whenAuthReady.and.resolveTo(false);
    expect(await guard.canActivate(undefined, { url: '/certificados' } as never)).toBe(login);
    expect(router.parseUrl).toHaveBeenCalledWith('/login');
    expect(oauth.initImplicitFlow).not.toHaveBeenCalled();
  });

  it('forces the password change route while a change is pending', async () => {
    auth.whenAuthReady.and.resolveTo(true);
    auth.isPasswordChangeRequired.and.returnValue(true);
    expect(await guard.canActivate(undefined, { url: '/certificados' } as never)).toBe(changePassword);
    expect(router.parseUrl).toHaveBeenCalledWith('/cambiar-clave');
    expect(await guard.canActivate(undefined, { url: '/cambiar-clave' } as never)).toBeTrue();
  });

  it('redirects away from the password screen when no change is pending', async () => {
    auth.whenAuthReady.and.resolveTo(true);
    expect(await guard.canActivate(undefined, { url: '/cambiar-clave' } as never)).toBe(changePassword);
    expect(router.parseUrl).toHaveBeenCalledWith('/certificados');
  });

  it('honors a valid WSO2 access token when running in WSO2 mode', async () => {
    auth.isLocalMode.and.returnValue(false);
    auth.whenAuthReady.and.resolveTo(false);
    oauth.hasValidAccessToken.and.returnValue(true);
    expect(await guard.canActivate(undefined, { url: '/certificados' } as never)).toBeTrue();
    expect(oauth.initImplicitFlow).not.toHaveBeenCalled();
  });
});
