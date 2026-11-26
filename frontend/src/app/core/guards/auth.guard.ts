/**
 * Archivo: auth.guard.ts.
 * Modulo: certificados.
 * Que hace: protege las rutas que requieren sesion.
 * Descripcion: espera la comprobacion de sesion mock o del token WSO2.
 */
import { Injectable } from '@angular/core';
import { CanActivate, Router, UrlTree } from '@angular/router';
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

  canActivate(): boolean | UrlTree | Promise<boolean | UrlTree> {
    if (this.auth.isMockMode()) {
      return this.auth.whenAuthReady().then((valid) => valid ? true : this.router.parseUrl('/login'));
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
