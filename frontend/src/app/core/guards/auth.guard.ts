/**
 * Archivo: auth.guard.ts.
 * Modulo: certificados.
 * Que hace: protege las rutas que requieren sesion.
 * Descripcion: en modo mock valida el estado local; en modo WSO2 valida el token.
 */
import { Injectable } from '@angular/core';
import { CanActivate, Router, UrlTree } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { environment } from 'src/environments/environment';
import { AuthService } from '../service/auth.service';


@Injectable({ providedIn: 'root' })
export class AuthGuard implements CanActivate {

  constructor(
    private readonly auth: AuthService,
    private readonly oAuthService: OAuthService,
    private readonly router: Router,
  ) {
  }

  canActivate(): boolean | UrlTree | Promise<boolean | UrlTree> {
    if (environment.authMode === 'mock') {
      return this.auth.isLoggedIn() ? true : this.router.parseUrl('/login');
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
