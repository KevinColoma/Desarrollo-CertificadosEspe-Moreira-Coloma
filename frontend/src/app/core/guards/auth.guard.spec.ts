/**
 * Archivo: auth.guard.spec.ts. Modulo: certificados.
 * Prueba el acceso a rutas locales, el cambio obligatorio de clave y el adaptador WSO2.
 */
import { TestBed } from '@angular/core/testing';
import { Router, UrlTree } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { AuthService } from '../service/auth.service';
import { authGuard } from './auth.guard';

describe('authGuard', () => {
  let auth: jasmine.SpyObj<AuthService>;
  let router: jasmine.SpyObj<Router>;
  let oauth: jasmine.SpyObj<OAuthService>;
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
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
        { provide: OAuthService, useValue: oauth },
      ],
    });
  });

  function run(url: string): boolean | UrlTree | Promise<boolean | UrlTree> {
    return (TestBed.runInInjectionContext(() => authGuard({} as never, { url } as never)) as boolean | UrlTree | Promise<boolean | UrlTree>);
  }

  it('waits for the backend before allowing an authenticated route', async () => {
    let answer: (valid: boolean) => void = () => undefined;
    auth.whenAuthReady.and.returnValue(new Promise<boolean>((resolve) => answer = resolve));
    const result = run('/certificados');
    expect(result instanceof Promise).toBeTrue();
    expect(router.parseUrl).not.toHaveBeenCalled();
    answer(true);
    expect(await result).toBeTrue();
  });

  it('returns the login UrlTree when the local session is absent', async () => {
    auth.whenAuthReady.and.resolveTo(false);
    expect(await run('/certificados')).toBe(login);
    expect(router.parseUrl).toHaveBeenCalledWith('/login');
    expect(oauth.initImplicitFlow).not.toHaveBeenCalled();
  });

  it('forces the password change route while a change is pending', async () => {
    auth.whenAuthReady.and.resolveTo(true);
    auth.isPasswordChangeRequired.and.returnValue(true);
    expect(await run('/certificados')).toBe(changePassword);
    expect(router.parseUrl).toHaveBeenCalledWith('/cambiar-clave');
    expect(await run('/cambiar-clave')).toBeTrue();
  });

  it('redirects away from the password screen when no change is pending', async () => {
    auth.whenAuthReady.and.resolveTo(true);
    expect(await run('/cambiar-clave')).toBe(changePassword);
    expect(router.parseUrl).toHaveBeenCalledWith('/certificados');
  });

  it('honors a valid WSO2 access token when running in WSO2 mode', async () => {
    auth.isLocalMode.and.returnValue(false);
    auth.whenAuthReady.and.resolveTo(false);
    oauth.hasValidAccessToken.and.returnValue(true);
    expect(await run('/certificados')).toBeTrue();
    expect(oauth.initImplicitFlow).not.toHaveBeenCalled();
  });
});
