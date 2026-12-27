/**
 * Archivo: my-certificate.service.spec.ts. Modulo: certificados.
 * Verifica la consulta paginada de certificados propios y la descarga del agrupado persistido.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MyCertificateService } from './my-certificate.service';

describe('MyCertificateService', () => {
  let service: MyCertificateService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(MyCertificateService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('lists own certificates with filters, pagination and credentials', () => {
    let total = 0;
    service.list({ page: 1, size: 10, kind: 'GRUPAL', query: 'cert', year: 2026 })
      .subscribe(page => total = page.totalElements);
    const request = http.expectOne(req => req.url === '/api/v1.0/private/me/certificates');
    expect(request.request.withCredentials).toBeTrue();
    expect(request.request.params.get('page')).toBe('1');
    expect(request.request.params.get('size')).toBe('10');
    expect(request.request.params.get('kind')).toBe('GRUPAL');
    expect(request.request.params.get('q')).toBe('cert');
    expect(request.request.params.get('year')).toBe('2026');
    request.flush({ items: [{ kind: 'GRUPAL', id: 4, identifier: 'CERT-GRUPAL-4',
      issuedAt: '2026-01-01T10:00:00', participationId: null, requestId: null, itemCount: 2 }],
    page: 1, size: 10, totalElements: 1, totalPages: 1 });
    expect(total).toBe(1);
  });

  it('omits cleared filters when listing', () => {
    service.list({ page: 0, size: 20, kind: null, query: null, year: null }).subscribe();
    const request = http.expectOne(req => req.url === '/api/v1.0/private/me/certificates');
    expect(request.request.params.keys().sort()).toEqual(['page', 'size']);
    request.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
  });

  it('downloads a stored grouped certificate as PDF blob', () => {
    let status = 0;
    service.groupedPdf(4).subscribe(response => status = response.status);
    const request = http.expectOne('/api/v1.0/private/me/grouped-certificates/4/pdf');
    expect(request.request.responseType).toBe('blob');
    expect(request.request.withCredentials).toBeTrue();
    request.flush(new Blob(['%PDF-'], { type: 'application/pdf' }));
    expect(status).toBe(200);
  });
});
