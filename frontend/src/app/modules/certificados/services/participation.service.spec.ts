/**
 * Archivo: participation.service.spec.ts. Modulo: certificados.
 * Verifica los GET del portafolio y los parametros permitidos.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ParticipationService } from './participation.service';

describe('ParticipationService', () => {
  const url = '/api/v1.0/private/me/participations';
  let service: ParticipationService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(ParticipationService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends only supported filters, paging and one sort to the own-portfolio endpoint', () => {
    service.list({
      category: 'PUBLICACION', participationStatus: 'COMPLETADA', page: 1, size: 10, sortField: 'name', direction: 'asc',
      query: 'proyecto', year: 2025,
    }).subscribe();
    const result = http.expectOne(req => req.url === url);
    const { request } = result;
    expect(request.method).toBe('GET');
    expect(request.withCredentials).toBeTrue();
    expect(request.headers.keys()).toEqual([]);
    expect(request.body).toBeNull();
    expect(request.params.keys().sort()).toEqual(['category', 'page', 'participationStatus', 'q', 'size', 'sort', 'year']);
    expect(request.params.get('category')).toBe('PUBLICACION');
    expect(request.params.get('participationStatus')).toBe('COMPLETADA');
    expect(request.params.get('q')).toBe('proyecto');
    expect(request.params.get('year')).toBe('2025');
    expect(request.params.get('page')).toBe('1');
    expect(request.params.get('size')).toBe('10');
    expect(request.params.getAll('sort')).toEqual(['name,asc']);
    result.flush({ items: [], page: 1, size: 10, totalPages: 0, totalElements: 0 });
  });

  it('omits cleared filters and does not send query parameters to the detail endpoint', () => {
    service.list({ category: null, participationStatus: null, page: 0, size: 20,
      sortField: 'startDate', direction: 'desc', query: null, year: null }).subscribe();
    const page = http.expectOne(req => req.url === url);
    expect(page.request.params.keys().sort()).toEqual(['page', 'size', 'sort']);
    page.flush({ items: [], page: 0, size: 20, totalPages: 0, totalElements: 0 });

    service.detail(9_999_999_999).subscribe();
    const detail = http.expectOne({ url: `${url}/9999999999`, method: 'GET' });
    expect(detail.request.withCredentials).toBeTrue();
    expect(detail.request.headers.keys()).toEqual([]);
    expect(detail.request.params.keys()).toEqual([]);
    detail.flush({});
  });

  it('rejects invalid IDs before issuing HTTP', () => {
    const error = jasmine.createSpy('invalid ID');
    for (const id of [0, -1, 1.5, 10_000_000_000]) {
      service.detail(id).subscribe({ error });
    }
    expect(error).toHaveBeenCalledTimes(4);
    http.expectNone(req => req.url.startsWith(url));
  });
});
