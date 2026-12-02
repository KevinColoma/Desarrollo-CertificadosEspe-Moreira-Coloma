/**
 * Archivo: mock-session.client.ts. Modulo: certificados.
 * Consume la sesion HTTP local y usa cada token CSRF solo en memoria.
 */
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, switchMap } from 'rxjs';
import { environment } from 'src/environments/environment';
import { MockMeResponse } from './auth.types';

interface CsrfResponse {
  headerName: string;
  token: string;
}

@Injectable({ providedIn: 'root' })
export class MockSessionClient {
  private readonly mockUrl = `${environment.appApiUrl}/dev/mock`;
  private readonly options = { withCredentials: true };

  constructor(private readonly http: HttpClient) {}

  context(): Observable<MockMeResponse> {
    return this.http.get<MockMeResponse>(`${environment.appApiUrl}/private/me`, this.options);
  }

  open(alias: string): Observable<MockMeResponse> {
    return this.withFreshCsrf(options => this.http.post<void>(`${this.mockUrl}/session`, { alias }, options)).pipe(
      // La sesion renovada invalida el token anterior.
      switchMap(() => this.csrf()),
      switchMap(() => this.context()),
    );
  }

  close(): Observable<void> {
    return this.withFreshCsrf(options => this.http.delete<void>(`${this.mockUrl}/session`, options));
  }

  withFreshCsrf<T>(send: (options: { withCredentials: boolean; headers: HttpHeaders }) => Observable<T>): Observable<T> {
    return this.csrf().pipe(switchMap(csrf => send(this.withCsrf(csrf))));
  }

  private csrf(): Observable<CsrfResponse> {
    return this.http.get<CsrfResponse>(`${this.mockUrl}/csrf`, this.options);
  }

  private withCsrf(csrf: CsrfResponse) {
    return { ...this.options, headers: new HttpHeaders().set(csrf.headerName, csrf.token) };
  }
}
