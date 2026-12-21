/**
 * Archivo: director-demo.service.spec.ts. Modulo: certificados.
 * Contratos HTTP de panel/firma, cookies y token CSRF fresco.
 */
import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { MockSessionClient } from 'src/app/core/auth/mock-session.client';
import { DirectorDemoService } from './director-demo.service';

describe('API director demo', () => {
  let api: DirectorDemoService;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule], providers: [DirectorDemoService, MockSessionClient] });
    api = TestBed.inject(DirectorDemoService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('consulta indicadores en backend con sesión', () => {
    api.dashboard().subscribe();
    const req = http.expectOne('/api/v1.0/private/director/dashboard');
    expect(req.request.withCredentials).toBeTrue(); expect(req.request.method).toBe('GET');
    req.flush({ totalProjects: 2, finishedProjects: 1, ongoingProjects: 1, departments: [] });
  });
  it('pagina la bandeja en backend', () => {
    api.pending(1, 10).subscribe();
    const req = http.expectOne('/api/v1.0/private/director/pending-signatures?page=1&size=10');
    expect(req.request.withCredentials).toBeTrue(); req.flush({ content: [], totalElements: 0, page: 1, size: 10 });
  });
  it('confirma solamente revisión con CSRF; no envía usuario, firma, estado ni fecha', () => {
    api.confirm({ caseId: 12000, requestId: 10000, reviewId: 13000, applicantName: '', title: '', analystName: '', reviewedAt: '' }).subscribe();
    http.expectOne('/api/v1.0/dev/mock/csrf').flush({ token: 'test-csrf', headerName: 'X-XSRF-TOKEN' });
    const req = http.expectOne('/api/v1.0/private/director/cases/12000/requests/10000/signature');
    expect(req.request.method).toBe('POST'); expect(req.request.withCredentials).toBeTrue();
    expect(req.request.headers.get('X-XSRF-TOKEN')).toBe('test-csrf');
    expect(req.request.body).toEqual({ expectedReviewId: 13000 }); req.flush({});
  });
});
