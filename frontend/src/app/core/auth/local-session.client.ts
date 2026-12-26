/**
 * Archivo: local-session.client.ts. Modulo: certificados.
 * Consume la sesion local basada en cookie (login, CSRF, clave y peticiones con token).
 */
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, map, switchMap } from 'rxjs';
import { environment } from 'src/environments/environment';
import { LocalMeResponse, QuickAccessAccount } from './auth.types';

interface CsrfResponse {
  headerName: string;
  token: string;
}

@Injectable({ providedIn: 'root' })
export class LocalSessionClient {
  private readonly authUrl = `${environment.appApiUrl}/auth`;
  private readonly apiUrl = environment.appApiUrl;
  private readonly options = { withCredentials: true };

  constructor(private readonly http: HttpClient) {}

  context(): Observable<LocalMeResponse> {
    return this.http.get<LocalMeResponse>(`${this.apiUrl}/private/me`, this.options);
  }

  quickAccess(): Observable<QuickAccessAccount[]> {
    return this.http.get<{ enabled: boolean; accounts: QuickAccessAccount[] }>(
      `${this.authUrl}/quick-access`, this.options).pipe(map(response => response.enabled ? response.accounts : []));
  }

  open(username: string, password: string): Observable<LocalMeResponse> {
    return this.withFreshCsrf(options =>
      this.http.post<void>(`${this.authUrl}/login`, { username, password }, options)).pipe(
      // La sesion renovada invalida el token CSRF anterior.
      switchMap(() => this.csrf()),
      switchMap(() => this.context()),
    );
  }

  changePassword(currentPassword: string, newPassword: string): Observable<LocalMeResponse> {
    return this.withFreshCsrf(options =>
      this.http.post<void>(`${this.authUrl}/password`, { currentPassword, newPassword }, options)).pipe(
      switchMap(() => this.csrf()),
      switchMap(() => this.context()),
    );
  }

  close(): Observable<void> {
    return this.withFreshCsrf(options => this.http.delete<void>(`${this.authUrl}/session`, options));
  }

  get<T>(path: string, params?: Record<string, string | number>): Observable<T> {
    return this.http.get<T>(`${this.apiUrl}${path}`, {
      ...this.options,
      params: params ? new HttpParams({ fromObject: params as Record<string, string> }) : undefined,
    });
  }

  send<T>(method: 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown): Observable<T> {
    return this.withFreshCsrf(options =>
      this.http.request<T>(method, `${this.apiUrl}${path}`, { ...options, body: body ?? null }));
  }

  download(path: string): Observable<Blob> {
    return this.http.get(`${this.apiUrl}${path}`, { ...this.options, responseType: 'blob' });
  }

  withFreshCsrf<T>(send: (options: { withCredentials: boolean; headers: HttpHeaders }) => Observable<T>): Observable<T> {
    return this.csrf().pipe(switchMap(csrf => send(this.withCsrf(csrf))));
  }

  private csrf(): Observable<CsrfResponse> {
    return this.http.get<CsrfResponse>(`${this.authUrl}/csrf`, this.options);
  }

  private withCsrf(csrf: CsrfResponse) {
    return { ...this.options, headers: new HttpHeaders().set(csrf.headerName, csrf.token) };
  }
}
