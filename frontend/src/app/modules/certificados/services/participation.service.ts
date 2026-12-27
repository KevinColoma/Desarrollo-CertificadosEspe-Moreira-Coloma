/**
 * Archivo: participation.service.ts. Modulo: certificados.
 * Consume las lecturas del portafolio usando la sesion gestionada por Spring.
 */
import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, throwError } from 'rxjs';
import { environment } from 'src/environments/environment';
import {
  ParticipationDetailResponseDTO,
  ParticipationPageResponseDTO,
  ParticipationQuery,
} from '../interfaces/participation-api.interface';

@Injectable({ providedIn: 'root' })
export class ParticipationService {
  private readonly baseUrl = `${environment.appApiUrl}/private/me/participations`;

  constructor(private readonly http: HttpClient) {}

  list(query: ParticipationQuery): Observable<ParticipationPageResponseDTO> {
    let params = new HttpParams()
      .set('page', query.page)
      .set('size', query.size)
      .set('sort', `${query.sortField},${query.direction}`);
    if (query.category !== null) {
      params = params.set('category', query.category);
    }
    if (query.participationStatus !== null) {
      params = params.set('participationStatus', query.participationStatus);
    }
    if (query.query && query.query.trim()) {
      params = params.set('q', query.query.trim());
    }
    if (query.year !== null) {
      params = params.set('year', query.year);
    }
    return this.http.get<ParticipationPageResponseDTO>(this.baseUrl, { params, withCredentials: true });
  }

  detail(participationId: number): Observable<ParticipationDetailResponseDTO> {
    if (!Number.isInteger(participationId) || participationId < 1 || participationId > 9_999_999_999) {
      return throwError(() => new RangeError('Identificador de participación inválido.'));
    }
    return this.http.get<ParticipationDetailResponseDTO>(`${this.baseUrl}/${participationId}`, {
      withCredentials: true,
    });
  }
}
