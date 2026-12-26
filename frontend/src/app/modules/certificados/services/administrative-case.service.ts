import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { timeout } from 'rxjs';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { environment } from 'src/environments/environment';
import { AdministrativeCaseDetail, AdministrativeCasePage, CaseAnalyst } from '../interfaces/administrative-case.interface';

@Injectable({ providedIn: 'root' })
export class AdministrativeCaseService {
  private readonly url = `${environment.appApiUrl}/private/administrative-cases`;
  constructor(private readonly http: HttpClient, private readonly session: LocalSessionClient) {}
  list(page = 0, size = 20) {
    return this.http.get<AdministrativeCasePage>(this.url, { params: { page, size }, withCredentials: true }).pipe(timeout(15000));
  }
  detail(caseId: number) {
    return this.http.get<AdministrativeCaseDetail>(`${this.url}/${caseId}`, { withCredentials: true }).pipe(timeout(15000));
  }
  analysts() {
    return this.http.get<CaseAnalyst[]>(`${this.url}/analysts`, { withCredentials: true }).pipe(timeout(15000));
  }
  assign(caseId: number, analystId: number) {
    return this.session.withFreshCsrf(options => this.http.post<AdministrativeCaseDetail>(
      `${this.url}/${caseId}/assignment`, { analystId }, options,
    )).pipe(timeout(15000));
  }
  start(caseId: number) {
    return this.session.withFreshCsrf(options => this.http.post<AdministrativeCaseDetail>(
      `${this.url}/${caseId}/start-attention`, {}, options,
    )).pipe(timeout(15000));
  }
  close(caseId: number) {
    return this.session.withFreshCsrf(options => this.http.post<AdministrativeCaseDetail>(
      `${this.url}/${caseId}/close`, {}, options,
    )).pipe(timeout(15000));
  }
}
