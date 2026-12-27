/**
 * Archivo: my-certificate.service.ts. Modulo: certificados.
 * Consulta el historial propio de certificados y descarga los agrupados persistidos.
 */
import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, timeout } from 'rxjs';
import { environment } from 'src/environments/environment';
import { MyCertificatePage, MyCertificateQuery } from '../interfaces/my-certificate.interface';

@Injectable({ providedIn: 'root' })
export class MyCertificateService {
  private readonly base = `${environment.appApiUrl}/private/me`;

  constructor(private readonly http: HttpClient) {}

  list(query: MyCertificateQuery): Observable<MyCertificatePage> {
    let params = new HttpParams().set('page', query.page).set('size', query.size);
    if (query.kind !== null) params = params.set('kind', query.kind);
    if (query.query && query.query.trim()) params = params.set('q', query.query.trim());
    if (query.year !== null) params = params.set('year', query.year);
    return this.http.get<MyCertificatePage>(`${this.base}/certificates`, { withCredentials: true, params })
      .pipe(timeout(30_000));
  }

  groupedPdf(id: number): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.base}/grouped-certificates/${id}/pdf`, {
      withCredentials: true, responseType: 'blob', observe: 'response',
    }).pipe(timeout(30_000));
  }
}
