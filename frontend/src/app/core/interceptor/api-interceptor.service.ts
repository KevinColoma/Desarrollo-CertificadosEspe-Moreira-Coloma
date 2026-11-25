/**
 * Archivo: api-interceptor.service.ts.
 * Modulo: certificados.
 * Que hace: agrega credenciales a las solicitudes HTTP.
 * Descripcion: en modo mock envia cabeceras de desarrollo; en WSO2 envia el Bearer token.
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
    if (req.headers.has('skip')) {
      return next.handle(req);
    }

    if (environment.authMode === 'mock') {
      const raw = localStorage.getItem('sigi-certificados-mock-session');
      if (!raw) {
        return next.handle(req);
      }

      try {
        const session = JSON.parse(raw) as { role: string; profile: { username: string } };
        return next.handle(req.clone({
          setHeaders: {
            'X-Mock-User': session.profile.username,
            'X-Mock-Role': session.role,
          },
        }));
      } catch {
        return next.handle(req);
      }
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
