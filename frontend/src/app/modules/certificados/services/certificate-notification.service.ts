/**
 * Archivo: certificate-notification.service.ts. Modulo: certificados.
 * Una consulta compartida cada 15 segundos; cancela y limpia avisos al cambiar sesion.
 */
import { DestroyRef, Inject, Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BehaviorSubject, EMPTY, Subject, catchError, defer, distinctUntilChanged, exhaustMap, merge, of,
  switchMap, takeUntil, takeWhile, tap, throwError, timeout, timer } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { CONFIRM_EXTERNAL_SIGNATURE, VIEW_ASSIGNED_EXTERNAL_CASES } from 'src/app/core/auth/auth.types';
import { environment } from 'src/environments/environment';
import { TECHNICAL_PDF_PREVIEW } from '../models/technical-pdf-feature';
import { CertificateNotificationInbox, CertificateNotificationState } from '../interfaces/certificate-notification.interface';

export const NOTIFICATION_POLL_MS = 15000;
const emptyState = (): CertificateNotificationState => ({ visible: false, items: [], total: 0, error: '' });

@Injectable({ providedIn: 'root' })
export class CertificateNotificationService {
  private readonly url = `${environment.appApiUrl}/private/certificate-notifications`;
  private readonly state = new BehaviorSubject<CertificateNotificationState>(emptyState());
  readonly state$ = this.state.asObservable();
  private readonly refresh = new Subject<void>();
  private readonly contextChanged = new Subject<void>();
  private readonly acknowledged = new Set<number>();
  private revision?: number;

  constructor(private readonly http: HttpClient, private readonly auth: AuthService,
              private readonly session: LocalSessionClient, destroy: DestroyRef,
              @Inject(TECHNICAL_PDF_PREVIEW) enabled: boolean) {
    if (!enabled || !auth.isLocalMode()) return;
    auth.sessionPermissions$.pipe(
      distinctUntilChanged((a,b) => a?.revision === b?.revision && a?.permissions.join() === b?.permissions.join()),
      switchMap(context => {
        this.contextChanged.next(); this.acknowledged.clear(); this.revision = context?.revision;
        const visible = !!context?.permissions.some(value =>
          value === CONFIRM_EXTERNAL_SIGNATURE || value === VIEW_ASSIGNED_EXTERNAL_CASES);
        this.state.next({ ...emptyState(), visible });
        if (!visible) return EMPTY;
        return merge(timer(0, NOTIFICATION_POLL_MS), this.refresh).pipe(
          exhaustMap(() => this.http.get<CertificateNotificationInbox>(this.url, { withCredentials: true }).pipe(
            timeout(10000),
            catchError((error: HttpErrorResponse) => of({ status: error.status })),
          )),
          tap(result => {
            if ('status' in result) {
              if (result.status === 401 && this.revision !== undefined) this.auth.expireLocalSession(this.revision);
              this.state.next([401,403,404].includes(result.status) ? emptyState()
                : { ...this.state.value, error: 'No se pudieron actualizar los avisos. Se reintentará automáticamente.' });
            } else {
              // Una consulta iniciada antes de marcar leido no debe resucitar ese aviso.
              const items = result.items.filter(item => !this.acknowledged.has(item.requestId));
              this.state.next({ visible: true, items,
                total: Math.max(0, result.total - (result.items.length - items.length)), error: '' });
            }
          }),
          takeWhile(result => !('status' in result && [401,403,404].includes(result.status)), true),
        );
      }),
      takeUntilDestroyed(destroy),
    ).subscribe();
    destroy.onDestroy(() => { this.contextChanged.next(); this.contextChanged.complete(); this.refresh.complete(); });
  }
  refreshNow() { if (this.state.value.visible) this.refresh.next(); }
  markRead(requestId: number) {
    if (!this.state.value.items.some(item => item.requestId === requestId && item.kind === 'SIGNED_CERTIFICATE')) return EMPTY;
    const revision = this.revision;
    return defer(() => revision !== this.revision ? EMPTY : this.session.withFreshCsrf(options =>
      this.http.post<void>(`${this.url}/${requestId}/read`, {}, options))).pipe(
      timeout(10000), takeUntil(this.contextChanged),
      tap(() => {
        this.acknowledged.add(requestId);
        const previous = this.state.value;
        const items = previous.items.filter(item => item.requestId !== requestId);
        this.state.next({ ...previous, items, total: Math.max(0, previous.total - (previous.items.length - items.length)), error: '' });
        this.refreshNow();
      }),
      catchError((error: HttpErrorResponse) => {
        if (error.status === 401 && this.revision !== undefined) this.auth.expireLocalSession(this.revision);
        return throwError(() => error);
      }),
    );
  }
}
