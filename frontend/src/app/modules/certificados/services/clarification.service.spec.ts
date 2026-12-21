import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { environment } from 'src/environments/environment';
import { ClarificationService } from './clarification.service';

describe('ClarificationService HTTP', () => {
  let api: ClarificationService;
  let http: HttpTestingController;
  const url = `${environment.appApiUrl}/private/administrative-cases/12000/requests/10001/clarification`;
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    api = TestBed.inject(ClarificationService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('consulta la revisión observada y aclaración con sesión', () => {
    api.context(12000, 10001).subscribe(); const request = http.expectOne(url);
    expect(request.request.withCredentials).toBeTrue(); expect(request.request.method).toBe('GET'); request.flush({});
  });
  it('registra con CSRF, UUID y revisión esperada sin identidad o fecha del cliente', () => {
    const body = { observedReviewId: 13001, reference: 'CORREO-1', summary: 'Información del libro' };
    api.register(12000, 10001, body, 'retry-key').subscribe();
    http.expectOne(`${environment.appApiUrl}/dev/mock/csrf`).flush({ headerName: 'X-XSRF-TOKEN', token: 'csrf' });
    const request = http.expectOne(url);
    expect(request.request.body).toEqual(body);
    expect(request.request.headers.get('Idempotency-Key')).toBe('retry-key');
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('csrf'); request.flush({});
  });
});
