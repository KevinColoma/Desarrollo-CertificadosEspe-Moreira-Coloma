import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { environment } from 'src/environments/environment';
import { AdministrativeCaseService } from './administrative-case.service';

describe('AdministrativeCaseService HTTP', () => {
  let service: AdministrativeCaseService;
  let http: HttpTestingController;
  const base = `${environment.appApiUrl}/private/administrative-cases`;
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(AdministrativeCaseService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('consulta páginas con sesión, sin enviar identidad ni scope del cliente', () => {
    service.list(1, 20).subscribe(); const request = http.expectOne(req => req.url === base);
    expect(request.request.params.keys()).toEqual(['page', 'size']);
    expect(request.request.params.get('page')).toBe('1'); expect(request.request.withCredentials).toBeTrue(); request.flush({});
  });
  it('consulta detalle por ID sin clave de recepción', () => {
    service.detail(12000).subscribe(); const request = http.expectOne(`${base}/12000`);
    expect(request.request.withCredentials).toBeTrue();
    expect(request.request.headers.has('Idempotency-Key')).toBeFalse(); request.flush({});
  });
  it('consulta el catálogo autorizado de analistas con sesión', () => {
    service.analysts().subscribe(); const request = http.expectOne(`${base}/analysts`);
    expect(request.request.withCredentials).toBeTrue(); request.flush([]);
  });
  it('asigna con CSRF y solo el analista elegido, nunca actor ni fecha', () => {
    service.assign(12000, 7603).subscribe();
    http.expectOne(`${environment.appApiUrl}/dev/mock/csrf`).flush({ headerName: 'X-XSRF-TOKEN', token: 'value' });
    const request = http.expectOne(`${base}/12000/assignment`);
    expect(request.request.method).toBe('POST'); expect(request.request.body).toEqual({ analystId: 7603 });
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('value'); request.flush({});
  });
  it('inicia atención con CSRF y cuerpo vacío, sin cambiar libremente el estado', () => {
    service.start(12000).subscribe();
    http.expectOne(`${environment.appApiUrl}/dev/mock/csrf`).flush({ headerName: 'X-XSRF-TOKEN', token: 'value' });
    const request = http.expectOne(`${base}/12000/start-attention`);
    expect(request.request.method).toBe('POST'); expect(request.request.body).toEqual({});
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('value');
    expect(request.request.withCredentials).toBeTrue(); request.flush({});
  });
  it('cierra mediante comando explícito con CSRF y sin fechas del cliente', () => {
    service.close(12000).subscribe();
    http.expectOne(`${environment.appApiUrl}/dev/mock/csrf`).flush({ headerName: 'X-XSRF-TOKEN', token: 'value' });
    const request = http.expectOne(`${base}/12000/close`);
    expect(request.request.method).toBe('POST'); expect(request.request.body).toEqual({});
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('value'); request.flush({});
  });
});
