/**
 * Archivo: api-interceptor.service.ts.
 * Modulo: certificados.
 * Que hace: agrega credenciales a las solicitudes HTTP.
 * Descripcion: la sesion mock usa cookies; solo el adaptador WSO2 agrega un Bearer token.
 */
import { HttpEvent, HttpHandler, HttpInterceptor, HttpRequest } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { OAuthService } from 'angular-oauth2-oidc';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';


@Injectable({ providedIn: 'root' })
export class ApiInterceptorService implements HttpInterceptor {

  constructor(private readonly oAuthService: OAuthService) {
  }

  intercept(req: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    if (req.headers.has('skip') || environment.authMode === 'local') {
      return next.handle(req);
    }

    const token = this.oAuthService.getAccessToken();
    if (!token) {
      return next.handle(req);
    }

    return next.handle(req.clone({
      setHeaders: { Authorization: `Bearer ${token}` },
    }));
  }
}
