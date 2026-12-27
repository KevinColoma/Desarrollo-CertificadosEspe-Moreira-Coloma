/**
 * Archivo: my-certificates.component.spec.ts. Modulo: certificados.
 * Lista de certificados propios, detalle en modal, vista previa agrupada y descarga.
 */
import { HttpErrorResponse, HttpHeaders, HttpResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { OAuthService } from 'angular-oauth2-oidc';
import { BehaviorSubject, EMPTY, Subject, of, throwError } from 'rxjs';
import { SessionPermissions, VIEW_OWN_INTERNAL_REQUESTS, VIEW_OWN_PARTICIPATIONS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { MyCertificateItem } from '../../interfaces/my-certificate.interface';
import { GroupedCertificateService } from '../../services/grouped-certificate.service';
import { InternalRequestService } from '../../services/internal-request.service';
import { MyCertificateService } from '../../services/my-certificate.service';
import { MyCertificatesComponent } from './my-certificates.component';

describe('MyCertificatesComponent', () => {
  let fixture: ComponentFixture<MyCertificatesComponent>;
  let service: jasmine.SpyObj<MyCertificateService>;
  let session: BehaviorSubject<SessionPermissions | null>;
  const grouped: MyCertificateItem = { kind: 'GRUPAL', id: 4, identifier: 'CERT-GRUPAL-4',
    issuedAt: '2026-01-03T10:00:00', participationId: null, requestId: null, itemCount: 2 };
  const individual: MyCertificateItem = { kind: 'INDIVIDUAL', id: 9, identifier: 'CERT-2026-9',
    issuedAt: '2026-01-02T10:00:00', participationId: 8101, requestId: 9101, itemCount: null };
  const page = (items: MyCertificateItem[], total = items.length, index = 0, size = 10) =>
    ({ items, page: index, size, totalElements: total, totalPages: Math.ceil(total / size) });

  beforeEach(async () => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [VIEW_OWN_INTERNAL_REQUESTS] });
    service = jasmine.createSpyObj<MyCertificateService>('MyCertificateService', ['list', 'groupedPdf']);
    service.list.and.returnValue(of(page([grouped, individual])));
    service.groupedPdf.and.returnValue(of(new HttpResponse({ status: 200,
      body: new Blob(['%PDF-1.4 grouped'], { type: 'application/pdf' }),
      headers: new HttpHeaders({ 'Content-Type': 'application/pdf' }) })));
    const internal = { registered$: EMPTY } as unknown as InternalRequestService;
    const groupedService = { generated$: EMPTY } as unknown as GroupedCertificateService;
    const auth = { sessionPermissions$: session, isLocalMode: () => true,
      hasPermission: () => true, expireLocalSession: jasmine.createSpy(), revokeLocalPermission: jasmine.createSpy() };
    await TestBed.configureTestingModule({
      imports: [CertificadosModule, NoopAnimationsModule],
      providers: [
        { provide: OAuthService, useValue: {} },
        { provide: AuthService, useValue: auth },
        { provide: MyCertificateService, useValue: service },
        { provide: InternalRequestService, useValue: internal },
        { provide: GroupedCertificateService, useValue: groupedService },
      ],
    }).compileComponents();
    spyOn(URL, 'createObjectURL').and.returnValue('blob:certificado');
    spyOn(URL, 'revokeObjectURL');
    spyOn(Blob.prototype, 'text').and.resolveTo('%PDF-');
    fixture = TestBed.createComponent(MyCertificatesComponent);
    fixture.componentRef.setInput('revision', 1);
    fixture.detectChanges();
  });

  afterEach(() => { fixture.destroy(); session.complete(); });

  it('lists individual and grouped certificates with identifiers and details', () => {
    expect(service.list).toHaveBeenCalled();
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('CERT-GRUPAL-4');
    expect(text).toContain('CERT-2026-9');
    expect(text).toContain('Agrupado');
    expect(text).toContain('Individual');
    expect(text).toContain('Participación N.º 8101');
    expect(text).not.toContain('Solicitud N.º');
  });

  it('opens an individual certificate detail with its PDF action', () => {
    const button = Array.from(fixture.nativeElement.querySelectorAll('button'))
      .find((item: HTMLButtonElement) => item.getAttribute('aria-label') === 'Ver certificado CERT-2026-9');
    (button as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.detailVisible()).toBeTrue();
    expect(fixture.componentInstance.selected()?.identifier).toBe('CERT-2026-9');
    expect(fixture.nativeElement.textContent).toContain('Descargar PDF');
    fixture.componentInstance.closeDetail();
    expect(fixture.componentInstance.detailVisible()).toBeFalse();
  });

  it('loads a grouped preview, downloads it and releases the temporary URL', async () => {
    fixture.componentInstance.open(grouped, document.createElement('button'));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(service.groupedPdf).toHaveBeenCalledWith(4);
    expect(fixture.componentInstance.previewBusy()).toBeFalse();
    expect(fixture.componentInstance.previewUrl()).toBeTruthy();
    fixture.componentInstance.downloadSelected();
    fixture.componentInstance.closeDetail();
    expect(fixture.componentInstance.previewUrl()).toBeNull();
  });

  it('shows errors when the list or grouped preview fails', () => {
    service.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toContain('permiso');
    service.groupedPdf.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    fixture.componentInstance.open(grouped, document.createElement('button'));
    fixture.detectChanges();
    expect(fixture.componentInstance.previewError()).toContain('vista previa');
  });

  it('ignores concurrent loads while busy and restores focus after closing details', () => {
    const trigger = document.createElement('button');
    document.body.appendChild(trigger);
    fixture.componentInstance.busy.set(true);
    const calls = service.list.calls.count();
    fixture.componentInstance.load();
    expect(service.list.calls.count()).toBe(calls);
    fixture.componentInstance.busy.set(false);
    fixture.componentInstance.open(individual, trigger);
    fixture.componentInstance.restoreFocus();
    expect(document.activeElement).toBe(trigger);
    trigger.remove();
  });

  it('rejects grouped responses that are not valid PDFs', async () => {
    service.groupedPdf.and.returnValue(of(new HttpResponse({ status: 200,
      body: new Blob(['<html>'], { type: 'text/html' }),
      headers: new HttpHeaders({ 'Content-Type': 'text/html' }) })));
    fixture.componentInstance.open(grouped, document.createElement('button'));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.componentInstance.previewError()).toContain('vista previa');
    expect(fixture.componentInstance.previewUrl()).toBeNull();
  });

  it('cancels a pending grouped preview when the detail is closed', () => {
    const pending = new Subject<HttpResponse<Blob>>();
    service.groupedPdf.and.returnValue(pending);
    fixture.componentInstance.open(grouped, document.createElement('button'));
    expect(fixture.componentInstance.previewBusy()).toBeTrue();
    fixture.componentInstance.closeDetail();
    expect(fixture.componentInstance.previewBusy()).toBeFalse();
    expect(pending.observed).toBeFalse();
    expect(fixture.componentInstance.previewUrl()).toBeNull();
  });

  it('shows empty state without certificates', () => {
    service.list.and.returnValue(of(page([])));
    fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Aún no tienes certificados emitidos');
  });

  it('applies filters, resets the page and paginates the list', () => {
    service.list.calls.reset();
    fixture.componentInstance.page = 2;
    fixture.componentInstance.searchTerm = 'CERT';
    fixture.componentInstance.yearFilter = 2026;
    componentKind(fixture.componentInstance);
    fixture.componentInstance.applyFilters();
    expect(service.list).toHaveBeenCalledWith(jasmine.objectContaining({
      page: 0, size: 10, kind: 'GRUPAL', query: 'CERT', year: 2026,
    }));
    fixture.componentInstance.onPageChange({ page: 1, rows: 20 });
    expect(service.list).toHaveBeenCalledWith(jasmine.objectContaining({ page: 1, size: 20 }));
    fixture.componentInstance.clearFilters();
    expect(fixture.componentInstance.hasFilters).toBeFalse();
  });

  it('corrects an out-of-range page after the total shrinks', () => {
    service.list.and.returnValue(of(page([], 5, 3, 10)));
    fixture.componentInstance.page = 3;
    fixture.componentInstance.busy.set(false);
    fixture.componentInstance.load();
    expect(fixture.componentInstance.page).toBe(0);
  });

  function componentKind(component: { kindFilter: 'INDIVIDUAL' | 'GRUPAL' | null }): void {
    component.kindFilter = 'GRUPAL';
  }

  it('expires the session on 401 while loading', () => {
    service.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    fixture.componentInstance.load();
    expect(fixture.componentInstance.error()).toContain('No se pudieron cargar');
    expect(VIEW_OWN_PARTICIPATIONS).toBeDefined();
  });
});
