/**
 * Archivo: participation-portfolio.component.spec.ts. Modulo: certificados.
 * Verifica la tabla remota y su interaccion con el dialogo.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed, fakeAsync, flushMicrotasks } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { CertificadosModule } from '../../certificados.module';
import { ParticipationPageResponseDTO, ParticipationSummaryResponseDTO } from '../../interfaces/participation-api.interface';
import { ParticipationPortfolioComponent } from './participation-portfolio.component';

describe('ParticipationPortfolioComponent', () => {
  const url = '/api/v1.0/private/me/participations';
  const row: ParticipationSummaryResponseDTO = {
    participationId: 11, name: 'Grupo académico', category: 'GRUPO', participationStatus: 'REGISTRADA',
    startDate: '2025-01-09T23:58:01', endDate: null, directProjectStatus: null,
    functions: ['Integrante', 'Editor, edición'],
  };
  let fixture: ComponentFixture<ParticipationPortfolioComponent>;
  let component: ParticipationPortfolioComponent;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [provideRouter([])],
    });
    fixture = TestBed.createComponent(ParticipationPortfolioComponent);
    component = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function request(page = 0, size = 20, sort = 'startDate,desc') {
    const req = http.expectOne(candidate => candidate.url === url);
    expect(req.request.params.get('page')).toBe(String(page));
    expect(req.request.params.get('size')).toBe(String(size));
    expect(req.request.params.get('sort')).toBe(sort);
    return req;
  }

  function page(items: ParticipationSummaryResponseDTO[], total = items.length, index = 0, size = 20): ParticipationPageResponseDTO {
    return { items, page: index, size, totalElements: total, totalPages: Math.ceil(total / size) };
  }

  it('loads once, keeps distinct periods, and displays dates and each function independently', fakeAsync(() => {
    expect(fixture.nativeElement.textContent).toContain('Cargando participaciones');
    request().flush(page([row, { ...row, participationId: 12, startDate: '2026-01-09T20:00:00' }]));
    fixture.detectChanges();
    flushMicrotasks();

    const rows = fixture.nativeElement.querySelectorAll('tbody tr');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('09/01/2025');
    expect(rows[0].textContent).not.toContain('23:58:01');
    expect(rows[0].textContent).toContain('Fin no registrado');
    expect(Array.from(rows[0].querySelectorAll('.function-tag'), (tag: Element) => tag.textContent?.trim()))
      .toEqual(['Integrante', 'Editor, edición']);
    expect(rows[1].textContent).toContain('09/01/2026');
    http.expectNone(req => req.url.startsWith(url));
  }));

  it('disables interpolation only on the two filters without suppressing border or focus', () => {
    request().flush(page([row]));
    fixture.detectChanges();
    const controls = fixture.nativeElement.querySelectorAll('.portfolio-filters .p-dropdown');
    expect(controls.length).toBe(2);
    for (const control of controls) {
      expect((control as HTMLElement).style.transitionProperty).toBe('none');
      expect((control as HTMLElement).style.boxShadow).toBe('');
      expect((control as HTMLElement).style.border).toBe('');
      expect((control as HTMLElement).style.outline).toBe('');
      expect(control.querySelector('[role="combobox"]').getAttribute('tabindex')).toBe('0');
    }
  });

  it('keeps the rendered rows and table height while reloading instead of collapsing the footer', fakeAsync(() => {
    request().flush(page([row, { ...row, participationId: 12 }]));
    fixture.detectChanges(); flushMicrotasks(); fixture.detectChanges();
    const table: HTMLElement = fixture.nativeElement.querySelector('.portfolio-table');
    const height = table.getBoundingClientRect().height;
    component.retry(); fixture.detectChanges(); flushMicrotasks(); fixture.detectChanges();
    expect(component.displayedItems.length).toBe(2);
    expect(fixture.nativeElement.querySelectorAll('tbody tr').length).toBe(2);
    expect(table.getAttribute('aria-busy')).toBe('true');
    expect(table.getBoundingClientRect().height).toBe(height);
    request().flush(page([row])); fixture.detectChanges(); flushMicrotasks();
    expect(component.displayedItems.length).toBe(1);
  }));

  it('uses the remote paginator, filters and single-field sort without equivalent requests', fakeAsync(() => {
    request().flush(page([row], 81));
    fixture.detectChanges();

    fixture.nativeElement.querySelector('button.p-paginator-next').click();
    flushMicrotasks();
    request(1).flush(page([row], 81, 1));
    fixture.detectChanges();
    component.onLazyLoad({ first: 20, rows: 20, sortField: 'startDate', sortOrder: -1 });
    flushMicrotasks();
    http.expectNone(req => req.url === url);

    component.filters.setValue({ category: 'GRUPO', participationStatus: 'REGISTRADA' });
    const filtered = request();
    expect(filtered.request.params.get('category')).toBe('GRUPO');
    expect(filtered.request.params.get('participationStatus')).toBe('REGISTRADA');
    filtered.flush(page([row], 31));
    fixture.detectChanges();

    fixture.nativeElement.querySelector('th[pSortableColumn="name"]').click();
    flushMicrotasks();
    request(0, 20, 'name,asc').flush(page([row], 31));
    fixture.detectChanges();
    flushMicrotasks();
    http.expectNone(req => req.url === url);

    component.onLazyLoad({ first: 10, rows: 10, sortField: 'name', sortOrder: -1 });
    flushMicrotasks();
    const sorted = request(0, 10, 'name,desc');
    expect(sorted.request.params.get('category')).toBe('GRUPO');
    sorted.flush(page([row], 31, 0, 10));
    fixture.detectChanges();
    flushMicrotasks();
    http.expectNone(req => req.url === url);
  }));

  it('keeps all three page sizes visible and sends one request per selection even for a short list', fakeAsync(() => {
    request().flush(page([row]));
    fixture.detectChanges();
    const trigger: HTMLElement = fixture.nativeElement.querySelector('.p-paginator .p-dropdown-trigger');
    const viewport: HTMLElement = fixture.nativeElement.querySelector('.portfolio-table');
    trigger.scrollIntoView({ block: 'center' });

    for (const size of [10, 50, 20]) {
      trigger.click();
      fixture.detectChanges();
      flushMicrotasks();

      const panel = document.querySelector<HTMLElement>('.p-dropdown-panel')!;
      const options = Array.from(panel.querySelectorAll<HTMLElement>('[role="option"]'));
      expect(options.map(option => option.textContent?.trim())).toEqual(['10', '20', '50']);
      expect(getComputedStyle(viewport).overflowY).toBe('auto');
      expect(panel.closest('.p-overlay')?.parentElement).toBe(document.body);
      for (const option of options) {
        const { left, top, width, height } = option.getBoundingClientRect();
        const painted = document.elementFromPoint(left + width / 2, top + height / 2);
        expect(painted?.closest('[role="option"]')).withContext(`Visible option ${option.textContent}`).toBe(option);
      }

      options.find(option => option.textContent?.trim() === String(size))!.click();
      fixture.detectChanges();
      flushMicrotasks();
      request(0, size).flush(page([row], 1, 0, size));
      fixture.detectChanges();
      flushMicrotasks();
      expect(fixture.nativeElement.querySelector('.p-paginator .p-dropdown-label').textContent.trim()).toBe(String(size));
      http.expectNone(req => req.url === url);
    }
  }));

  it('uses the neutral SIGI surface and text tokens for function labels without changing their text', () => {
    request().flush(page([row]));
    fixture.detectChanges();
    const host: HTMLElement = fixture.nativeElement;
    const tags = Array.from(host.querySelectorAll<HTMLElement>('.function-tag'));
    expect(tags.map(tag => tag.textContent)).toEqual(row.functions);
    expect(host.querySelector('.function-tags .p-tag-info')).toBeNull();

    for (const [surface, text] of [
      ['rgb(248, 249, 250)', 'rgb(33, 37, 41)'],
      ['rgb(77, 81, 88)', 'rgba(255, 255, 255, 0.87)'],
    ]) {
      host.style.setProperty('--surface-100', surface);
      host.style.setProperty('--text-color', text);
      for (const tag of tags) {
        expect(getComputedStyle(tag).backgroundColor).toBe(surface);
        expect(getComputedStyle(tag).color).toBe(text);
      }
    }
  });

  it('cancels old queries and distinguishes empty results from a connection error', fakeAsync(() => {
    const initial = request();
    component.filters.controls.category.setValue('GRUPO');
    const previous = request();
    component.filters.controls.participationStatus.setValue('REGISTRADA');
    expect(initial.cancelled).toBeTrue();
    expect(previous.cancelled).toBeTrue();
    request().error(new ProgressEvent('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No se pudo conectar');
    expect(fixture.nativeElement.textContent).not.toContain('No hay participaciones');

    component.retry();
    const retry = request();
    expect(retry.request.params.get('participationStatus')).toBe('REGISTRADA');
    retry.flush(page([]));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No hay participaciones que coincidan');

    component.clearFilters();
    expect(request().request.params.keys().sort()).toEqual(['page', 'size', 'sort']);
  }));

  it('applies text and year filters through the advanced search form', fakeAsync(() => {
    request().flush(page([row]));
    fixture.detectChanges();
    component.advancedFilters.setValue({ query: '  proyecto ', year: 2025 });
    component.applyAdvancedFilters();
    const filtered = request();
    expect(filtered.request.params.get('q')).toBe('proyecto');
    expect(filtered.request.params.get('year')).toBe('2025');
    filtered.flush(page([row]));
    component.clearFilters();
    const cleared = request();
    expect(cleared.request.params.keys().sort()).toEqual(['page', 'size', 'sort']);
    cleared.flush(page([row]));
  }));

  it('recovers one out-of-range page after the remote total has fallen', fakeAsync(() => {
    request().flush(page([row], 65));
    fixture.detectChanges();
    component.onLazyLoad({ first: 60, rows: 20 });
    flushMicrotasks();
    request(3).flush(page([], 22, 3));
    request(1).flush(page([row], 22, 1));
    fixture.detectChanges();
    flushMicrotasks();
    expect(component.query.page).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Participaciones encontradas: 22');
    http.expectNone(req => req.url === url);
  }));

  it('preserves filters, sort and page when a detail is closed', fakeAsync(() => {
    request().flush(page([row], 65));
    component.filters.controls.category.setValue('GRUPO');
    request().flush(page([row], 65));
    component.onLazyLoad({ first: 0, rows: 20, sortField: 'name', sortOrder: 1 });
    flushMicrotasks();
    request(0, 20, 'name,asc').flush(page([row], 65));
    component.onLazyLoad({ first: 20, rows: 20 });
    flushMicrotasks();
    request(1, 20, 'name,asc').flush(page([row], 65, 1));
    fixture.detectChanges();

    const button = fixture.nativeElement.querySelector('button[aria-label="Ver detalle de Grupo académico"]');
    button.click();
    fixture.detectChanges();
    const detail = http.expectOne(`${url}/11`);
    fixture.nativeElement.querySelector('button[aria-label="Cerrar detalle"]').click();
    fixture.detectChanges();
    flushMicrotasks();

    expect(detail.cancelled).toBeTrue();
    expect(component.selectedId).toBeNull();
    expect(component.query).toEqual(jasmine.objectContaining({ page: 1, category: 'GRUPO', sortField: 'name' }));
    expect(document.activeElement).toBe(button);
    http.expectNone(req => req.url.startsWith(url));
  }));
});
