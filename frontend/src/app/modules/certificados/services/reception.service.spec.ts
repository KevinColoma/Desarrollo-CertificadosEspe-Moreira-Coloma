import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ReceptionService } from './reception.service';
import { environment } from 'src/environments/environment';

describe('ReceptionService HTTP', () => {
  let service: ReceptionService;
  let http: HttpTestingController;
  const url = `${environment.appApiUrl}/private/reception`;
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(ReceptionService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('busca solicitantes por nombre, cédula, ID, correo o departamento', () => {
    service.searchApplicants('Exdocente').subscribe();
    const request = http.expectOne(req => req.url === `${url}/applicants`);
    expect(request.request.params.get('q')).toBe('Exdocente');
    expect(request.request.withCredentials).toBeTrue(); request.flush([]);
  });
  it('consulta por identificación exacta con sesión', () => {
    service.applicant('SYNTHETIC-EXT-1').subscribe();
    const request = http.expectOne(req => req.url === `${url}/applicant`);
    expect(request.request.params.get('identification')).toBe('SYNTHETIC-EXT-1');
    expect(request.request.withCredentials).toBeTrue(); request.flush({});
  });
  it('obtiene CSRF antes de registrar y envía la clave separada del cuerpo', () => {
    const input = { personId: 7701, sender: 'external@example.test', subject: 'Pedido', summary: 'Tres certificados',
      receivedAt: '2026-01-01T09:00:00-05:00', participationIds: [8301, 8302, 8303] };
    service.register(input, 'retry-key').subscribe();
    http.expectOne(`${environment.appApiUrl}/auth/csrf`).flush({ headerName: 'X-XSRF-TOKEN', token: 'csrf-value' });
    const request = http.expectOne(`${url}/cases`);
    expect(request.request.body).toEqual(input); expect(request.request.headers.get('Idempotency-Key')).toBe('retry-key');
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-value');
    expect(request.request.withCredentials).toBeTrue(); request.flush({});
  });
  it('consulta solo el caso exacto mediante sesión y clave de recepción', () => {
    service.detail(12000, 'retry-key').subscribe();
    const request = http.expectOne(`${url}/cases/12000`);
    expect(request.request.method).toBe('GET'); expect(request.request.headers.get('Idempotency-Key')).toBe('retry-key');
    expect(request.request.withCredentials).toBeTrue(); request.flush({});
  });
});
