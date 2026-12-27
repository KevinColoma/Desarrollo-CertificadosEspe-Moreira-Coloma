/**
 * Archivo: director-demo.component.spec.ts. Modulo: certificados.
 * Panel backend, firma, bloqueo de doble envio y estabilidad del modal.
 */
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CommonModule } from '@angular/common';
import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { DropdownModule } from 'primeng/dropdown';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';
import { PaginatorModule } from 'primeng/paginator';
import { BehaviorSubject, of, Subject, throwError } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { SessionPermissions, VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { PendingDetail, PendingSignature, SignatureReceipt } from '../../interfaces/director-demo.interface';
import { DirectorDemoService } from '../../services/director-demo.service';
import { DirectorDemoComponent } from './director-demo.component';
import { NavigationStateDirective } from '../../components/module-navigation/navigation-state';

describe('Director demo H2', () => {
  let fixture: ComponentFixture<DirectorDemoComponent>;
  let component: DirectorDemoComponent;
  let api: jasmine.SpyObj<DirectorDemoService>;
  let auth: jasmine.SpyObj<AuthService>;
  let session: BehaviorSubject<SessionPermissions | null>;
  let route: BehaviorSubject<{ mode: string }>;
  const item: PendingSignature = { caseId: 12000, requestId: 10000, reviewId: 13000, applicantName: 'Exdocente Demo',
    title: 'Proyecto integral', analystName: 'Analista Uno', reviewedAt: '2026-12-13T10:00:00' };
  const detail: PendingDetail = {
    caseInfo: { caseId: 12000, subject: 'Tres certificados', personId: 7701, applicantName: 'Exdocente Demo',
      receivedAt: '2026-12-13T09:00:00', state: 'EN_REVISION', analystId: 7603, analystName: 'Analista Uno',
      assignerId: 7603, assignedAt: '2026-12-13T09:05:00', startedAt: '2026-12-13T09:10:00' },
    summary: 'Solicitud manual', request: { requestId: 10000, participationId: 8301, state: 'APROBADA',
      category: 'PROYECTO', title: 'Proyecto integral', startDate: null, endDate: null, functions: [], clarification: null },
    reviews: [{ reviewId: 13000, analystId: 7603, reviewedAt: '2026-12-13T10:00:00', resolution: 'EMITIR',
      reason: 'Revisión manual' }],
  };
  const receipt: SignatureReceipt = { caseId: 12000, requestId: 10000, reviewId: 13000, confirmedBy: 7602,
    confirmedAt: '2026-12-13T11:00:00', certificateId: 10000, identifier: 'SYNTHETIC-EXT-LAB-10000' };
  const previewResponse = () => new HttpResponse({ body: new Blob(['%PDF-'], { type: 'application/pdf' }), status: 200,
    headers: new HttpHeaders({ 'Content-Type': 'application/pdf' }) });
  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE] });
    route = new BehaviorSubject({ mode: 'dashboard' });
    api = jasmine.createSpyObj('DirectorDemoService', ['dashboard', 'pending', 'pendingDetail', 'previewPending', 'confirm']);
    api.dashboard.and.returnValue(of({ totalProjects: 7, finishedProjects: 2, ongoingProjects: 3,
      departments: [{ department: 'Departamento de prueba', projects: 7 }] }));
    api.pending.and.returnValue(of({ content: [item], totalElements: 1, page: 0, size: 20 }));
    api.pendingDetail.and.returnValue(of(detail));
    api.previewPending.and.returnValue(of(previewResponse()));
    api.confirm.and.returnValue(of(receipt));
    spyOn(URL, 'createObjectURL').and.returnValue('blob:preview');
    spyOn(URL, 'revokeObjectURL');
    auth = jasmine.createSpyObj('AuthService', ['isLocalMode', 'expireLocalSession', 'revokeLocalPermission'], { sessionPermissions$: session });
    auth.isLocalMode.and.returnValue(true);
    TestBed.configureTestingModule({
      declarations: [DirectorDemoComponent, NavigationStateDirective],
      imports: [CommonModule, FormsModule, ButtonModule, DialogModule, DropdownModule, InputTextModule,
        MessageModule, PaginatorModule, NoopAnimationsModule],
      providers: [{ provide: DirectorDemoService, useValue: api }, { provide: AuthService, useValue: auth },
        { provide: ActivatedRoute, useValue: { data: route } }, { provide: TECHNICAL_PDF_PREVIEW, useValue: true }],
    });
    fixture = TestBed.createComponent(DirectorDemoComponent); component = fixture.componentInstance; fixture.detectChanges();
  });
  afterEach(() => { fixture.destroy(); session.complete(); route.complete(); });
  it('renders the three backend KPIs and a doughnut without fixed totals', () => {
    expect(api.dashboard).toHaveBeenCalledTimes(1); expect(api.pending).not.toHaveBeenCalled();
    expect(component.dashboard?.totalProjects).toBe(7);
    expect(fixture.nativeElement.querySelector('.kpis').textContent).toContain('7');
    expect(fixture.nativeElement.textContent).toContain('Departamento de prueba');
    expect(fixture.nativeElement.querySelectorAll('.kpis article').length).toBe(3);
    expect(fixture.nativeElement.querySelector('.bar')).toBeNull();
    expect(fixture.nativeElement.querySelector('.department-doughnut').getAttribute('aria-label')).toContain('7 proyectos');
    expect(fixture.nativeElement.querySelector('.department-segment').getAttribute('d')).toBe(component.departmentSegments[0].path);
    expect(component.departmentSegments[0].percentage).toBe(100);
    expect(fixture.nativeElement.querySelector('.department-legend').textContent).toContain('100 %');
  });
  it('derives five segments, counts and percentages totalling 100 from the response', () => {
    api.dashboard.and.returnValue(of({ totalProjects: 8, finishedProjects: 4, ongoingProjects: 4,
      departments: [
        { department: 'Computación', projects: 2 }, { department: 'Eléctrica', projects: 2 },
        { department: 'Exactas', projects: 1 }, { department: 'Mecánica', projects: 2 },
        { department: 'Seguridad', projects: 1 },
      ] }));
    component.load(); fixture.detectChanges();
    const segments = component.departmentSegments;
    expect(segments.map(item => item.percentage)).toEqual([25, 25, 12.5, 25, 12.5]);
    expect(segments.map(item => item.offset)).toEqual([0, 25, 50, 62.5, 87.5]);
    expect(segments.reduce((total, item) => total + item.percentage, 0)).toBe(100);
    expect(segments.reduce((total, item) => total + item.projects, 0)).toBe(8);
    expect(new Set(segments.map(item => item.color)).size).toBe(5);
    const host: HTMLElement = fixture.nativeElement;
    expect(host.querySelectorAll('.department-segment').length).toBe(5);
    expect(host.querySelectorAll('.department-legend li').length).toBe(5);
    expect(host.querySelectorAll('.kpis article strong')[1].textContent).toBe('4');
    expect(host.querySelectorAll('.kpis article strong')[0].textContent).toBe('8');
    expect(host.querySelectorAll('.kpis article strong')[2].textContent).toBe('4');
    for (const [index, row] of Array.from(host.querySelectorAll('.department-legend li')).entries()) {
      expect(row.textContent).toContain(segments[index].department);
      expect(row.textContent).toContain(`${segments[index].percentage} %`);
    }
  });
  it('muestra las categorías ampliadas, la producción por departamento y las publicaciones por año y cuartil', () => {
    api.dashboard.and.returnValue(of({ totalProjects: 8, finishedProjects: 4, ongoingProjects: 4,
      departments: [{ department: 'Computación', projects: 8 }],
      categories: [
        { key: 'PROYECTOS', label: 'Proyectos de investigación', total: 8, details: [{ label: 'En ejecución', value: 4 }] },
        { key: 'LIBROS', label: 'Libros', total: 7, details: [{ label: 'Con ISBN', value: 5 }] },
      ],
      productionByDepartment: [{ department: 'Computación', projects: 8, books: 2, publications: 3,
        groups: 1, networks: 1, total: 15 }],
      publicationsByYear: [{ year: 2025, count: 3 }], publicationsByQuartile: [{ quartile: 'Q1', count: 2 }] }));
    component.load(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.category-kpi').length).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('Producción por departamento');
    expect(fixture.nativeElement.textContent).toContain('Publicaciones por año');
    expect(fixture.nativeElement.textContent).toContain('Publicaciones por cuartil');
    expect(fixture.nativeElement.textContent).toContain('Q1');
  });
  it('handles an empty dashboard without a misleading ring or invalid proportions', () => {
    api.dashboard.and.returnValue(of({ totalProjects: 0, finishedProjects: 0, ongoingProjects: 0, departments: [] }));
    component.load(); fixture.detectChanges();
    expect(component.departmentSegments).toEqual([]);
    expect(fixture.nativeElement.querySelector('.department-doughnut')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('No hay proyectos registrados.');
    expect(fixture.nativeElement.querySelectorAll('.kpis article').length).toBe(3);
  });
  it('renders operational cards, quality coverage, trends and server filters', () => {
    api.dashboard.and.returnValue(of({ totalProjects: 8, finishedProjects: 4, ongoingProjects: 4,
      generatedAt: '2026-06-01T10:00:00',
      departments: [{ department: 'Computación', projects: 4 }, { department: 'Eléctrica', projects: 4 }],
      categories: [], productionByDepartment: Array.from({ length: 6 }, (unused, index) => ({
        department: 'Depto ' + index, projects: 1, books: 0, publications: 1, groups: 0, networks: 0, total: 2,
      })),
      publicationsByYear: [{ year: 2025, count: 3 }, { year: 2024, count: 1 }],
      projectsByYear: [{ year: 2025, count: 2 }],
      publicationsByQuartile: [{ quartile: 'Q1', count: 2 }],
      operational: { pendingSignatures: 1, receivedCases: 1, assignedCases: 2, inReviewCases: 3,
        openCases: 6, closedCases: 4, issuedCertificates: 5, groupedCertificates: 2 },
      quality: { booksWithIsbn: 5, publicationsWithDoi: 4, publicationsWithQuartile: 3,
        projectsWithDepartment: 7, totalBooks: 7, totalPublications: 5, totalProjects: 8 } }));
    component.load(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.operational-strip').textContent).toContain('6');
    expect(fixture.nativeElement.querySelectorAll('.quality-card').length).toBe(4);
    expect(fixture.nativeElement.querySelector('.quality-card').textContent).toContain('71.4');
    expect(fixture.nativeElement.querySelectorAll('.bar-chart').length).toBe(2);
    expect(fixture.nativeElement.querySelectorAll('table tbody tr').length).toBeGreaterThan(0);
    component.setDashboardYear(2025);
    expect(api.dashboard).toHaveBeenCalledWith({ year: 2025, department: null });
    component.setDashboardDepartment('Computación');
    component.clearDashboardFilters();
    expect(api.dashboard).toHaveBeenCalledWith({ year: null, department: null });
  });
  it('filters and paginates pending signatures with page size options', () => {
    route.next({ mode: 'signatures' }); fixture.detectChanges();
    component.signatureQuery = 'Demo'; component.signatureFrom = '2026-01-01'; component.signatureTo = '2026-12-31';
    component.searchSignatures();
    expect(api.pending).toHaveBeenCalledWith(0, 20, { query: 'Demo', from: '2026-01-01', to: '2026-12-31' });
    component.onSignaturePage({ page: 1, rows: 10 });
    expect(api.pending).toHaveBeenCalledWith(1, 10, jasmine.objectContaining({ query: 'Demo' }));
    component.clearSignatureFilters();
    expect(api.pending.calls.mostRecent().args).toEqual([0, 10, { query: '', from: null, to: null }]);
  });
  it('carga la bandeja y confirma solo tras la acción del modal', () => {
    route.next({ mode: 'signatures' }); component.open(item); fixture.detectChanges();
    expect(api.confirm).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).not.toContain('Simulación H2: esta acción no aplica una firma electrónica ni otorga validez institucional.');
    expect(fixture.nativeElement.textContent).toContain('Cancelar');
    expect(fixture.nativeElement.textContent).toContain('Confirmar firma simulada');
    component.confirm(); fixture.detectChanges();
    expect(api.confirm).toHaveBeenCalledOnceWith(item); expect(component.receipt).toEqual(receipt);
    expect(fixture.nativeElement.textContent).toContain('7602');
  });
  it('bloquea doble clic y reintenta la misma revisión ante respuesta incierta', () => {
    route.next({ mode: 'signatures' }); const pending = new Subject<SignatureReceipt>(); api.confirm.and.returnValue(pending);
    component.open(item); component.confirm(); component.confirm();
    expect(api.confirm).toHaveBeenCalledTimes(1); component.close(); expect(component.visible).toBeTrue();
    pending.error({ status: 0 }); component.close(); expect(component.visible).toBeTrue();
    api.confirm.and.returnValue(of(receipt)); component.confirm();
    expect(api.confirm.calls.allArgs()).toEqual([[item], [item]]);
  });
  it('conserva el cierre hasta onHide y entonces refresca la bandeja sin parpadeo', () => {
    route.next({ mode: 'signatures' }); component.open(item); component.confirm(); component.close();
    component.open(item); expect(component.visible).toBeFalse(); expect(component.closing).toBeTrue();
    component.hidden(); expect(api.pending).toHaveBeenCalledTimes(2); expect(component.selected).toBeUndefined();
  });
  it('cancelar no genera emisión', () => {
    route.next({ mode: 'signatures' }); component.open(item); component.close(); component.hidden();
    expect(api.confirm).not.toHaveBeenCalled(); expect(component.visible).toBeFalse();
  });
  it('un conflicto no presenta firma exitosa y permite cerrar', () => {
    route.next({ mode: 'signatures' });
    api.confirm.and.returnValue(throwError(() => ({ status: 409, error: { message: 'Actualiza la bandeja.' } })));
    component.open(item); component.confirm();
    expect(component.receipt).toBeUndefined(); expect(component.dialogMessage).toContain('Actualiza');
    component.close(); expect(component.visible).toBeFalse();
  });
  it('cancela y retira datos al cambiar de sesión', () => {
    route.next({ mode: 'signatures' }); const pending = new Subject<SignatureReceipt>(); api.confirm.and.returnValue(pending);
    component.open(item); component.confirm(); session.next(null); pending.next(receipt);
    expect(component.receipt).toBeUndefined(); expect(component.signatures).toBeUndefined(); expect(component.visible).toBeFalse();
  });
  it('no carga datos para el analista ni WSO2', () => {
    api.dashboard.calls.reset(); session.next({ revision: 2, permissions: ['REVIEW_ASSIGNED_EXTERNAL_REQUEST'] });
    expect(component.allowed).toBeFalse(); expect(api.dashboard).not.toHaveBeenCalled();
    auth.isLocalMode.and.returnValue(false);
    session.next({ revision: 3, permissions: [VIEW_DIRECTOR_DASHBOARD] }); expect(api.dashboard).not.toHaveBeenCalled();
  });
  it('retira datos y revoca permiso ante 403 backend', () => {
    api.dashboard.and.returnValue(throwError(() => ({ status: 403 }))); component.load();
    expect(auth.revokeLocalPermission).toHaveBeenCalledWith(1, VIEW_DIRECTOR_DASHBOARD);
    expect(component.dashboard).toBeUndefined(); expect(component.allowed).toBeFalse();
  });
});
