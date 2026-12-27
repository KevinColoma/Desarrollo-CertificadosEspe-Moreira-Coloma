import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { environment } from 'src/environments/environment';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { ReceptionApplicant, ReceptionApplicantCandidate, ReceptionCreate, ReceptionDetail }
  from '../interfaces/reception.interface';
import { timeout } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class ReceptionService {
  private readonly url = `${environment.appApiUrl}/private/reception`;
  constructor(private readonly http: HttpClient, private readonly session: LocalSessionClient) {}
  searchApplicants(query: string) {
    return this.http.get<ReceptionApplicantCandidate[]>(`${this.url}/applicants`, {
      params: { q: query }, withCredentials: true,
    }).pipe(timeout(15000));
  }
  applicant(identification: string) {
    return this.http.get<ReceptionApplicant>(`${this.url}/applicant`, {
      params: { identification }, withCredentials: true,
    }).pipe(timeout(15000));
  }
  register(input: ReceptionCreate, key: string) {
    return this.session.withFreshCsrf(options => this.http.post<ReceptionDetail>(`${this.url}/cases`, input, {
      ...options, headers: options.headers.set('Idempotency-Key', key),
    })).pipe(timeout(15000));
  }
  detail(caseId: number, key: string) {
    return this.http.get<ReceptionDetail>(`${this.url}/cases/${caseId}`, {
      withCredentials: true, headers: new HttpHeaders().set('Idempotency-Key', key),
    }).pipe(timeout(15000));
  }
}
