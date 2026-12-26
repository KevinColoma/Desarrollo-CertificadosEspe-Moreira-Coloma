/**
 * Archivo: auth.guard.ts. Modulo: certificados.
 * Protege las rutas que requieren sesion y fuerza el cambio de clave cuando corresponde.
 */
import { Injectable } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivate, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { AuthService } from '../service/auth.service';

@Injectable({ providedIn: 'root' })
export class AuthGuard implements CanActivate {

  constructor(
    private readonly auth: AuthService,
    private readonly oAuthService: OAuthService,
    private readonly router: Router,
  ) {
  }

  canActivate(route?: ActivatedRouteSnapshot, state?: RouterStateSnapshot): boolean | UrlTree | Promise<boolean | UrlTree> {
    if (this.auth.isLocalMode()) {
      return this.auth.whenAuthReady().then((valid) => {
        if (!valid) {
          return this.router.parseUrl('/login');
        }
        const url = (state?.url ?? '').split('?')[0];
        if (this.auth.isPasswordChangeRequired() && url !== '/cambiar-clave') {
          return this.router.parseUrl('/cambiar-clave');
        }
        if (!this.auth.isPasswordChangeRequired() && url === '/cambiar-clave') {
          return this.router.parseUrl('/certificados');
        }
        return true;
      });
    }

    return this.auth.whenAuthReady().then((authenticated) => {
      if (authenticated || this.oAuthService.hasValidAccessToken()) {
        return true;
      }

      this.oAuthService.initImplicitFlow();
      return false;
    });
  }
}
