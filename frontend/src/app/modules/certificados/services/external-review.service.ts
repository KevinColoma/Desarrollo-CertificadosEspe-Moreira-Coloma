import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { timeout } from 'rxjs';
import { environment } from 'src/environments/environment';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { ExternalDecision, ExternalReviewHistory } from '../interfaces/external-review.interface';

@Injectable({ providedIn: 'root' })
export class ExternalReviewService {
  private readonly url = `${environment.appApiUrl}/private/administrative-cases`;
  constructor(private readonly http: HttpClient, private readonly session: LocalSessionClient) {}
  history(caseId: number, requestId: number) {
    return this.http.get<ExternalReviewHistory>(`${this.url}/${caseId}/requests/${requestId}/reviews`,
      { withCredentials: true }).pipe(timeout(15000));
  }
  decide(caseId: number, requestId: number, decision: ExternalDecision) {
    return this.session.withFreshCsrf(options => this.http.post<ExternalReviewHistory>(
      `${this.url}/${caseId}/requests/${requestId}/reviews`, decision, options,
    )).pipe(timeout(15000));
  }
  download(caseId: number, requestId: number) {
    return this.http.get(`${this.url}/${caseId}/requests/${requestId}/certificate.pdf`,
      { withCredentials: true, responseType: 'blob', observe: 'response' }).pipe(timeout(15000));
  }
  preview(caseId: number, requestId: number) {
    return this.http.get(`${this.url}/${caseId}/requests/${requestId}/certificate-preview.pdf`,
      { withCredentials: true, responseType: 'blob', observe: 'response' }).pipe(timeout(30000));
  }
}
