/**
 * Archivo: auth.guard.ts. Modulo: certificados.
 * Protege las rutas que requieren sesion y fuerza el cambio de clave cuando corresponde.
 */
import { inject } from '@angular/core';
import { CanActivateFn, Router, UrlTree } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { AuthService } from '../service/auth.service';

export const authGuard: CanActivateFn = (_route, state): boolean | UrlTree | Promise<boolean | UrlTree> => {
  const auth = inject(AuthService);
  const oAuthService = inject(OAuthService);
  const router = inject(Router);
  if (auth.isLocalMode()) {
    return auth.whenAuthReady().then((valid) => {
      if (!valid) {
        return router.parseUrl('/login');
      }
      const url = (state?.url ?? '').split('?')[0];
      if (auth.isPasswordChangeRequired() && url !== '/cambiar-clave') {
        return router.parseUrl('/cambiar-clave');
      }
      if (!auth.isPasswordChangeRequired() && url === '/cambiar-clave') {
        return router.parseUrl('/certificados');
      }
      return true;
    });
  }

  return auth.whenAuthReady().then((authenticated) => {
    if (authenticated || oAuthService.hasValidAccessToken()) {
      return true;
    }

    oAuthService.initImplicitFlow();
    return false;
  });
};
