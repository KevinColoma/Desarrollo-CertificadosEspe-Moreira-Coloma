/**
 * Archivo: certificate.service.ts.
 * Modulo: certificados.
 * Que hace: consume el CRUD de certificados del backend.
 * Descripcion: la URL base se toma de environment y apunta a la API del modulo.
 */
import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';
import { CertificateDTO, CertificateRequestDTO } from '../interfaces/certificate-api.interface';


@Injectable({ providedIn: 'root' })
export class CertificateService {

  private readonly baseUrl = `${environment.appApiUrl}/private/certificates`;

  constructor(private readonly http: HttpClient) {
  }

  findAll(): Observable<CertificateDTO[]> {
    return this.http.get<CertificateDTO[]>(this.baseUrl);
  }

  findById(id: number): Observable<CertificateDTO> {
    return this.http.get<CertificateDTO>(`${this.baseUrl}/${id}`);
  }

  create(request: CertificateRequestDTO): Observable<CertificateDTO> {
    return this.http.post<CertificateDTO>(this.baseUrl, request);
  }

  update(id: number, request: CertificateRequestDTO): Observable<CertificateDTO> {
    return this.http.put<CertificateDTO>(`${this.baseUrl}/${id}`, request);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }
}
