import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { environment } from 'src/environments/environment';
import { ExternalReviewService } from './external-review.service';

describe('ExternalReviewService HTTP', () => {
  let service: ExternalReviewService;
  let http: HttpTestingController;
  const base = `${environment.appApiUrl}/private/administrative-cases/12000/requests/10000`;
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(ExternalReviewService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('consulta historial con sesión y ambos IDs, sin enviar analista o titular', () => {
    service.history(12000, 10000).subscribe();
    const request = http.expectOne(`${base}/reviews`);
    expect(request.request.method).toBe('GET'); expect(request.request.withCredentials).toBeTrue(); request.flush({});
  });
  it('confirma solo resolución y motivo con token CSRF nuevo', () => {
    service.decide(12000, 10000, { resolution: 'EMITIR', reason: 'Ensayo' }).subscribe();
    http.expectOne(`${environment.appApiUrl}/dev/mock/csrf`).flush({ headerName: 'X-XSRF-TOKEN', token: 'value' });
    const request = http.expectOne(`${base}/reviews`);
    expect(request.request.body).toEqual({ resolution: 'EMITIR', reason: 'Ensayo' });
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('value');
    expect(request.request.withCredentials).toBeTrue(); request.flush({});
  });
  it('descarga Blob por caso y solicitud con sesión, sin escribir ni reenviar una decisión', () => {
    service.download(12000, 10000).subscribe();
    const request = http.expectOne(`${base}/certificate.pdf`);
    expect(request.request.method).toBe('GET'); expect(request.request.responseType).toBe('blob');
    expect(request.request.withCredentials).toBeTrue(); request.flush(new Blob());
  });
  it('envía la revisión previa como control de versión para la segunda decisión', () => {
    service.decide(12000, 10000, { resolution: 'EMITIR', reason: 'Segunda revisión', expectedReviewId: 13001 }).subscribe();
    http.expectOne(`${environment.appApiUrl}/dev/mock/csrf`).flush({ headerName: 'X-XSRF-TOKEN', token: 'value' });
    const request = http.expectOne(`${base}/reviews`);
    expect(request.request.body).toEqual({ resolution: 'EMITIR', reason: 'Segunda revisión', expectedReviewId: 13001 });
    request.flush({});
  });
});
