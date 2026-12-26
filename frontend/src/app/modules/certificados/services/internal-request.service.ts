/**
 * Archivo: internal-request.service.ts. Modulo: certificados.
 * Consume el seguimiento y envia altas solo dentro de la sesion autorizada.
 */
import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { EMPTY, Observable, Subject, defer, filter, map, takeUntil, tap, timeout } from 'rxjs';
import { CREATE_OWN_INTERNAL_REQUEST } from 'src/app/core/auth/auth.types';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { AuthService } from 'src/app/core/service/auth.service';
import { environment } from 'src/environments/environment';
import { InternalRequestPageResponseDTO, InternalRequestResponseDTO } from '../interfaces/internal-request-api.interface';

@Injectable({ providedIn: 'root' })
export class InternalRequestService {
  private readonly url = `${environment.appApiUrl}/private/me/certificate-requests`;
  private readonly registered = new Subject<number>();
  readonly registered$ = this.registered.asObservable();

  constructor(private readonly http: HttpClient, private readonly localSession: LocalSessionClient,
              private readonly auth: AuthService) {}

  list(page: number, size: number, participationId?: number, issuedOnly = false): Observable<InternalRequestPageResponseDTO> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (participationId !== undefined) {
      params = params.set('participationId', participationId);
    }
    if (issuedOnly) {
      params = params.set('issuedOnly', true);
    }
    return this.http.get<InternalRequestPageResponseDTO>(this.url, { params, withCredentials: true });
  }

  detail(requestId: number): Observable<InternalRequestResponseDTO> {
    return this.http.get<InternalRequestResponseDTO>(`${this.url}/${requestId}`, { withCredentials: true });
  }

  technicalPreview(requestId: number): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.url}/${requestId}/technical-preview.pdf`, {
      withCredentials: true, responseType: 'blob', observe: 'response',
    }).pipe(timeout(15_000));
  }

  register(participationId: number, revision: number): Observable<{ request: InternalRequestResponseDTO; created: boolean }> {
    const obsoleteSession$ = this.auth.sessionPermissions$.pipe(filter(session =>
      session?.revision !== revision || !session.permissions.includes(CREATE_OWN_INTERNAL_REQUEST),
    ));
    return defer(() => this.auth.isLocalMode()
      ? this.localSession.withFreshCsrf(options => this.http.post<InternalRequestResponseDTO>(
        this.url, { participationId }, { ...options, observe: 'response' },
      ))
      : EMPTY,
    ).pipe(
      timeout(15_000),
      takeUntil(obsoleteSession$),
      map(({ body, status }) => {
        if (!body || body.participationId !== participationId || (status !== 201 && status !== 200)) {
          throw new Error('Unexpected internal request response.');
        }
        return { request: body, created: status === 201 };
      }),
      tap(() => this.registered.next(revision)),
    );
  }
}
