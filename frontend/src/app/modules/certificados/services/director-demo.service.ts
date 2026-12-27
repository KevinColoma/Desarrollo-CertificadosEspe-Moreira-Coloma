/**
 * Archivo: director-demo.service.ts. Modulo: certificados.
 * Consultas backend y confirmacion con CSRF, sin estados/identidades del cliente.
 */
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { timeout } from 'rxjs';
import { environment } from 'src/environments/environment';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { DirectorDashboard, DirectorDashboardFilters, PendingDetail, PendingSignature, PendingSignatureFilters,
  PendingSignaturePage, SignatureReceipt } from '../interfaces/director-demo.interface';

@Injectable({ providedIn: 'root' })
export class DirectorDemoService {
  private readonly url = `${environment.appApiUrl}/private/director`;
  constructor(private readonly http: HttpClient, private readonly session: LocalSessionClient) {}
  dashboard(filters?: DirectorDashboardFilters) {
    let params = new HttpParams();
    if (filters?.year != null) params = params.set('year', filters.year);
    if (filters?.department) params = params.set('department', filters.department);
    return this.http.get<DirectorDashboard>(`${this.url}/dashboard`, { withCredentials: true, params })
      .pipe(timeout(15000));
  }
  pending(page: number, size = 20, filters?: PendingSignatureFilters) {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters?.query && filters.query.trim()) params = params.set('q', filters.query.trim());
    if (filters?.from) params = params.set('from', filters.from);
    if (filters?.to) params = params.set('to', filters.to);
    return this.http.get<PendingSignaturePage>(`${this.url}/pending-signatures`,
      { withCredentials: true, params }).pipe(timeout(15000));
  }
  pendingDetail(caseId: number, requestId: number) {
    return this.http.get<PendingDetail>(
      `${this.url}/pending-signatures/${caseId}/requests/${requestId}`,
      { withCredentials: true }).pipe(timeout(15000));
  }
  previewPending(caseId: number, requestId: number) {
    return this.http.get(
      `${this.url}/pending-signatures/${caseId}/requests/${requestId}/preview.pdf`,
      { withCredentials: true, responseType: 'blob', observe: 'response' }).pipe(timeout(30000));
  }
  confirm(item: PendingSignature) {
    return this.session.withFreshCsrf(options => this.http.post<SignatureReceipt>(
      `${this.url}/cases/${item.caseId}/requests/${item.requestId}/signature`,
      { expectedReviewId: item.reviewId }, options)).pipe(timeout(15000));
  }
}
