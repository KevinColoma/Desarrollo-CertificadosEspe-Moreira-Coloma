import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { timeout } from 'rxjs';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { environment } from 'src/environments/environment';
import { ClarificationContext, ClarificationInput } from '../interfaces/external-review.interface';

@Injectable({ providedIn: 'root' })
export class ClarificationService {
  constructor(private readonly http: HttpClient, private readonly session: LocalSessionClient) {}
  private url(caseId: number, requestId: number) {
    return `${environment.appApiUrl}/private/administrative-cases/${caseId}/requests/${requestId}/clarification`;
  }
  context(caseId: number, requestId: number) {
    return this.http.get<ClarificationContext>(this.url(caseId, requestId), { withCredentials: true }).pipe(timeout(15000));
  }
  register(caseId: number, requestId: number, input: ClarificationInput, key: string) {
    return this.session.withFreshCsrf(options => this.http.post<ClarificationContext>(this.url(caseId, requestId), input,
      { ...options, headers: options.headers.set('Idempotency-Key', key) },
    )).pipe(timeout(15000));
  }
}
