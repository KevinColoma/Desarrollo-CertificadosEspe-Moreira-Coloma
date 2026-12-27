/**
 * Archivo: participation-portfolio.component.ts. Modulo: certificados.
 * Mantiene la consulta remota y la seleccion de detalle en la vista autorizada.
 */
import { ChangeDetectionStrategy, Component, DestroyRef, EventEmitter, Inject, Input, OnChanges, Output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup } from '@angular/forms';
import { TableLazyLoadEvent } from 'primeng/table';
import { Observable, Subject, asapScheduler, auditTime, catchError, map, of, startWith, switchMap } from 'rxjs';
import { GENERATE_OWN_GROUPED_CERTIFICATE, SessionPermissions } from 'src/app/core/auth/auth.types';
import {
  ParticipationCategory,
  ParticipationPageResponseDTO,
  ParticipationQuery,
  ParticipationStatus,
  ParticipationSummaryResponseDTO,
} from '../../interfaces/participation-api.interface';
import { CATEGORY_LABELS, STATUS_LABELS, formatLocalDate } from '../../models/participation-display';
import { AccessFailure, httpStatus, participationError } from '../../models/participation-error';
import { ParticipationService } from '../../services/participation.service';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';

const DEFAULT_QUERY: ParticipationQuery = {
  category: null, participationStatus: null, page: 0, size: 20, sortField: 'startDate', direction: 'desc',
  query: null, year: null,
};

type PageState =
  | { kind: 'loading' | 'blocked' }
  | { kind: 'ready'; result: ParticipationPageResponseDTO }
  | { kind: 'error'; message: string };

@Component({
  selector: 'app-participation-portfolio',
  templateUrl: './participation-portfolio.component.html',
  styleUrls: ['./participation-portfolio.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ParticipationPortfolioComponent implements OnChanges {
  @Input() session: SessionPermissions | null = null;
  @Output() readonly accessFailure = new EventEmitter<AccessFailure>();

  readonly filters = new FormGroup({
    category: new FormControl<ParticipationCategory | null>(null),
    participationStatus: new FormControl<ParticipationStatus | null>(null),
  });
  readonly advancedFilters = new FormGroup({
    query: new FormControl<string>('', { nonNullable: true }),
    year: new FormControl<number | null>(null),
  });
  readonly categoryOptions = [
    { label: 'Todas las categorías', value: null },
    ...Object.entries(CATEGORY_LABELS).map(([value, label]) => ({ label, value })),
  ];
  readonly statusOptions = [
    { label: 'Todos los estados', value: null },
    ...Object.entries(STATUS_LABELS).map(([value, label]) => ({ label, value })),
  ];
  readonly categoryLabel = (category: ParticipationCategory) => CATEGORY_LABELS[category];
  readonly statusLabel = (status: ParticipationStatus) => STATUS_LABELS[status];
  readonly formatDate = formatLocalDate;
  readonly pageSizes = [10, 20, 50];
  // Sin interpolar fondo, borde o aro al sustituir el tema. Los estilos de foco
  // siguen activos e instantaneos; no se suprimen outline/border/box-shadow.
  readonly filterDropdownStyle = { 'transition-property': 'none' };
  readonly trackParticipation = (_index: number, row: ParticipationSummaryResponseDTO) => row.participationId;

  query = DEFAULT_QUERY;
  totalRecords = 0;
  selectedId: number | null = null;
  selectionVisible = false;
  selectedItems: ParticipationSummaryResponseDTO[] = [];
  selectedIds: number[] = [];
  generating = false;
  displayedItems: ParticipationSummaryResponseDTO[] = [];
  private detailTrigger?: HTMLButtonElement;
  private selectionTrigger?: HTMLButtonElement;
  private readonly requests = new Subject<ParticipationQuery>();
  private readonly tableEvents = new Subject<TableLazyLoadEvent>();
  readonly state$ = this.requests.pipe(
    startWith(DEFAULT_QUERY),
    switchMap(query => this.loadPage(query)),
  );

  constructor(private readonly service: ParticipationService, destroyRef: DestroyRef,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly demonstration: boolean) {
    this.filters.valueChanges.pipe(takeUntilDestroyed(destroyRef)).subscribe(() => {
      this.updateQuery({ ...this.query, ...this.filters.getRawValue(), page: 0 });
    });
    // PrimeNG puede emitir por separado al sincronizar sortField y sortOrder.
    this.tableEvents.pipe(auditTime(0, asapScheduler), takeUntilDestroyed(destroyRef))
      .subscribe(event => this.applyTableState(event));
  }

  get canGenerate(): boolean {
    return this.demonstration && !!this.session?.permissions.includes(GENERATE_OWN_GROUPED_CERTIFICATE);
  }

  ngOnChanges(): void {
    this.clearSelection();
    this.selectionVisible = false;
    this.displayedItems = [];
  }

  openSelection(trigger: HTMLButtonElement): void {
    if (!this.canGenerate) return;
    this.selectionTrigger = trigger;
    this.selectionVisible = true;
  }

  closeSelection(): void {
    if (this.generating) return;
    this.selectionVisible = false;
  }

  restoreSelectionFocus(): void {
    if (this.selectionTrigger?.isConnected) {
      this.selectionTrigger.focus();
    }
    this.selectionTrigger = undefined;
  }

  isSelected(id: number): boolean { return this.selectedIds.includes(id); }

  toggleSelection(row: ParticipationSummaryResponseDTO, checked: boolean): void {
    if (!this.canGenerate || this.generating) return;
    const items = this.selectedItems.filter(item => item.participationId !== row.participationId);
    if (checked && items.length < 50) items.push(row);
    this.selectedItems = items;
    this.selectedIds = items.map(item => item.participationId);
  }

  clearSelection(): void {
    this.selectedItems = [];
    this.selectedIds = [];
  }

  get hasFilters(): boolean {
    return this.query.category !== null || this.query.participationStatus !== null
      || this.query.query !== null || this.query.year !== null;
  }

  applyAdvancedFilters(): void {
    const raw = this.advancedFilters.getRawValue();
    const queryText = raw.query.trim();
    const rawYear = raw.year === null || raw.year === undefined ? null : Number(raw.year);
    const year = rawYear !== null && Number.isInteger(rawYear) && rawYear >= 2000 && rawYear <= 2100
      ? rawYear : null;
    this.updateQuery({ ...this.query, query: queryText || null, year, page: 0 });
  }

  clearFilters(): void {
    this.filters.reset({ category: null, participationStatus: null }, { emitEvent: false });
    this.advancedFilters.reset({ query: '', year: null }, { emitEvent: false });
    this.updateQuery({ ...this.query, category: null, participationStatus: null, query: null, year: null, page: 0 });
  }

  resetQuery(): void {
    this.filters.reset({ category: null, participationStatus: null }, { emitEvent: false });
    this.advancedFilters.reset({ query: '', year: null }, { emitEvent: false });
    this.updateQuery(DEFAULT_QUERY, true);
  }

  onLazyLoad(event: TableLazyLoadEvent): void {
    this.tableEvents.next(event);
  }

  private applyTableState(event: TableLazyLoadEvent): void {
    const size = event.rows != null && this.pageSizes.includes(event.rows) ? event.rows : this.query.size;
    const sortField = event.sortField === 'name' || event.sortField === 'startDate'
      ? event.sortField : this.query.sortField;
    let direction = this.query.direction;
    if (event.sortOrder === 1) {
      direction = 'asc';
    } else if (event.sortOrder === -1) {
      direction = 'desc';
    }
    const resetPage = size !== this.query.size || sortField !== this.query.sortField || direction !== this.query.direction;
    const first = event.first ?? this.query.page * size;
    const page = resetPage ? 0 : Math.floor(first / size);
    this.updateQuery({ ...this.query, page, size, sortField, direction });
  }

  retry(): void {
    this.requests.next(this.query);
  }

  openDetail(id: number, trigger: HTMLButtonElement): void {
    this.detailTrigger = trigger;
    this.selectedId = id;
  }

  closeDetail(): void {
    this.selectedId = null;
  }

  restoreFocus(): void {
    if (this.detailTrigger?.isConnected) {
      this.detailTrigger.focus();
    }
    this.detailTrigger = undefined;
  }

  private updateQuery(query: ParticipationQuery, force = false): void {
    const current = this.query;
    if (!force && query.category === current.category && query.participationStatus === current.participationStatus
        && query.page === current.page && query.size === current.size && query.sortField === current.sortField
        && query.direction === current.direction && query.query === current.query && query.year === current.year) {
      return;
    }
    this.query = query;
    this.requests.next(query);
  }

  private loadPage(query: ParticipationQuery): Observable<PageState> {
    return this.service.list(query).pipe(
      switchMap(result => {
        // Una sola correccion si el total cambio mientras se navegaba por el listado.
        if (result.items.length === 0 && result.totalElements > 0 && query.page >= result.totalPages) {
          this.query = { ...query, page: Math.max(0, result.totalPages - 1) };
          return this.service.list(this.query);
        }
        return of(result);
      }),
      map((result): PageState => {
        this.totalRecords = result.totalElements;
        this.displayedItems = result.items;
        return { kind: 'ready', result };
      }),
      catchError((error: unknown): Observable<PageState> => {
        const status = httpStatus(error);
        if (status === 401 || status === 403) {
          this.displayedItems = [];
          this.closeDetail();
          this.clearSelection();
          this.accessFailure.emit(status);
          return of({ kind: 'blocked' });
        }
        return of({ kind: 'error', message: participationError(status) });
      }),
      startWith<PageState>({ kind: 'loading' }),
    );
  }
}
