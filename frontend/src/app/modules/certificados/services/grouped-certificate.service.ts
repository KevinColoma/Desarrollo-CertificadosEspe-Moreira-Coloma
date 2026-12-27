/**
 * Archivo: grouped-certificate.service.ts. Modulo: certificados.
 * Genera un unico PDF sintetico con CSRF; sin solicitudes previas ni contenido del cliente.
 */
import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { EMPTY, Subject, defer, filter, takeUntil, tap, timeout } from 'rxjs';
import { GENERATE_OWN_GROUPED_CERTIFICATE } from 'src/app/core/auth/auth.types';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { AuthService } from 'src/app/core/service/auth.service';
import { environment } from 'src/environments/environment';

@Injectable({ providedIn: 'root' })
export class GroupedCertificateService {
  private readonly generated = new Subject<void>();
  readonly generated$ = this.generated.asObservable();

  constructor(private readonly http: HttpClient, private readonly mock: LocalSessionClient,
              private readonly auth: AuthService) {}

  generate(participationIds: readonly number[], revision: number) {
    return this.request('generate', participationIds, revision);
  }
  preview(participationIds: readonly number[], revision: number) {
    return this.request('preview', participationIds, revision);
  }
  private request(action: 'generate' | 'preview', participationIds: readonly number[], revision: number) {
    const ids = [...participationIds].sort((a, b) => a - b);
    const obsolete = this.auth.sessionPermissions$.pipe(filter(session =>
      session?.revision !== revision || !session.permissions.includes(GENERATE_OWN_GROUPED_CERTIFICATE)));
    return defer(() => this.auth.isLocalMode() && this.auth.hasPermission(GENERATE_OWN_GROUPED_CERTIFICATE)
      ? this.mock.withFreshCsrf(options => this.http.post(
        `${environment.appApiUrl}/private/me/grouped-certificates/${action}`,
        { participationIds: ids }, { ...options, responseType: 'blob', observe: 'response' },
      )) : EMPTY,
    ).pipe(tap(() => { if (action === 'generate') this.generated.next(); }), timeout(30_000),
      takeUntil(obsolete));
  }
}
