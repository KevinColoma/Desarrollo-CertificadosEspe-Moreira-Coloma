/**
 * Archivo: my-certificates.component.ts. Modulo: certificados.
 * Historial de certificados emitidos (individuales y agrupados) con detalle en modal.
 */
import { DOCUMENT } from '@angular/common';
import { HttpResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, Inject, Input, OnChanges, OnDestroy, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, filter, finalize, from, map, merge, switchMap, takeUntil } from 'rxjs';
import { VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { MyCertificateItem, MyCertificateQuery } from '../../interfaces/my-certificate.interface';
import { httpStatus } from '../../models/participation-error';
import { formatLocalDate } from '../../models/participation-display';
import { GroupedCertificateService } from '../../services/grouped-certificate.service';
import { InternalRequestService } from '../../services/internal-request.service';
import { MyCertificateService } from '../../services/my-certificate.service';

@Component({
  selector: 'app-my-certificates',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card" aria-labelledby="my-certificates-title">
      <div class="my-certificates-head">
        <h2 id="my-certificates-title">Mis certificados</h2>
        <button pButton type="button" label="Actualizar" icon="pi pi-refresh" class="p-button-outlined"
          [loading]="busy()" [disabled]="busy()" (click)="load()"></button>
      </div>
      <p class="text-color-secondary">Consulta y descarga los certificados emitidos a tu nombre.</p>
      <form class="my-certificates-filters" aria-label="Filtros de certificados" (ngSubmit)="applyFilters()">
        <div>
          <label for="certificates-query">Buscar</label>
          <input pInputText id="certificates-query" [(ngModel)]="searchTerm" name="searchTerm"
            maxlength="100" placeholder="Identificador o participación" [disabled]="busy()" />
        </div>
        <div>
          <label for="certificates-kind">Tipo</label>
          <p-dropdown inputId="certificates-kind" [options]="kindOptions" optionLabel="label" optionValue="value"
            [ngModel]="kindFilter" (ngModelChange)="setKindFilter($event)" name="kindFilter" [disabled]="busy()" />
        </div>
        <div>
          <label for="certificates-year">Año de emisión</label>
          <input pInputText type="number" id="certificates-year" [(ngModel)]="yearFilter" name="yearFilter"
            min="2000" max="2100" placeholder="Todos" [disabled]="busy()" />
        </div>
        <button pButton type="submit" label="Filtrar" icon="pi pi-filter" [disabled]="busy()"></button>
        <button pButton type="button" label="Limpiar filtros" class="p-button-outlined"
          [disabled]="!hasFilters || busy()" (click)="clearFilters()"></button>
      </form>
      @if (error()) {
        <div role="alert" class="my-certificates-error">
          <p-message severity="error" [text]="error()" />
          <button pButton type="button" label="Reintentar" (click)="load()"></button>
        </div>
      }
      @if (busy() && !items().length) { <output>Cargando certificados…</output> }
      @if (items().length) {
        <p class="my-certificates-count" role="status">{{ total }} certificado(s) encontrado(s)</p>
        <div class="table-scroll">
          <table>
            <thead>
              <tr><th scope="col">Certificado</th><th scope="col">Tipo</th><th scope="col">Detalle</th><th scope="col">Emitido</th><th scope="col">Acción</th></tr>
            </thead>
            <tbody>
              @for (item of items(); track item.kind + '-' + item.id) {
                <tr>
                  <td><strong>{{ item.identifier }}</strong></td>
                  <td>{{ item.kind === 'GRUPAL' ? 'Agrupado' : 'Individual' }}</td>
                  <td>
                    @if (item.kind === 'GRUPAL') {
                      {{ item.itemCount }} participación(es)
                    } @else {
                      Participación N.º {{ item.participationId }}
                    }
                  </td>
                  <td>{{ formatDate(item.issuedAt) }}</td>
                  <td>
                    <button #certificateButton pButton type="button" label="Ver certificado" class="p-button-text"
                      [attr.aria-label]="'Ver certificado ' + item.identifier"
                      [disabled]="previewBusy()" (click)="open(item, certificateButton)"></button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div [class.pagination-busy]="busy()" [attr.aria-busy]="busy()">
          <p-paginator [first]="page * pageSize" [rows]="pageSize" [totalRecords]="total"
            [rowsPerPageOptions]="pageSizes" [showCurrentPageReport]="true"
            currentPageReportTemplate="Mostrando {first}–{last} de {totalRecords} certificados"
            (onPageChange)="onPageChange($event)" />
        </div>
      } @else if (!busy() && !error()) {
        @if (hasFilters) {
          <p>No hay certificados que coincidan con los filtros.</p>
          <button pButton type="button" label="Limpiar filtros" class="p-button-text" (click)="clearFilters()"></button>
        } @else {
          <p>Aún no tienes certificados emitidos.</p>
        }
      }
    </section>

    <p-dialog [header]="selected() ? 'Certificado ' + selected()!.identifier : 'Certificado'"
      closeAriaLabel="Cerrar detalle del certificado" styleClass="certificate-dialog" [visible]="detailVisible()"
      [modal]="true" [draggable]="false" [resizable]="false" [blockScroll]="true"
      (visibleChange)="!$event && closeDetail()" (onHide)="restoreFocus()"
      [style]="{width:'54rem',maxWidth:'calc(100vw - 2rem)'}" [breakpoints]="{'640px':'calc(100vw - 1rem)'}">
      @if (selected(); as item) {
        <dl class="certificate-facts">
          <div><dt>Identificador</dt><dd>{{ item.identifier }}</dd></div>
          <div><dt>Tipo</dt><dd>{{ item.kind === 'GRUPAL' ? 'Certificado agrupado' : 'Certificado individual' }}</dd></div>
          <div><dt>Fecha de emisión</dt><dd>{{ formatDate(item.issuedAt) }}</dd></div>
          @if (item.kind === 'GRUPAL') {
            <div><dt>Participaciones incluidas</dt><dd>{{ item.itemCount }}</dd></div>
          } @else {
            <div><dt>Participación</dt><dd>N.º {{ item.participationId }}</dd></div>
          }
        </dl>
        @if (item.kind === 'INDIVIDUAL' && item.requestId !== null) {
          <app-technical-pdf-preview [requestId]="item.requestId" [revision]="revision" />
        }
        @if (item.kind === 'GRUPAL') {
          @if (previewBusy()) { <output>Preparando vista previa del certificado…</output> }
          @if (previewError()) { <p role="alert">{{ previewError() }}</p> }
          @if (previewUrl(); as url) {
            <iframe class="pdf-preview-frame" [src]="url" title="Vista previa del certificado en PDF"></iframe>
            <div class="dialog-actions">
              <button pButton type="button" label="Descargar PDF" icon="pi pi-download" (click)="downloadSelected()"></button>
            </div>
          }
        }
      }
      <ng-template pTemplate="footer">
        <button pButton type="button" label="Cerrar" class="p-button-text" (click)="closeDetail()"></button>
      </ng-template>
    </p-dialog>
  `,
  styles: [`
    .my-certificates-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; }
    .my-certificates-head h2 { margin: 0; }
    .my-certificates-error { display: flex; flex-wrap: wrap; align-items: center; gap: .75rem; margin-block: .75rem; }
    .my-certificates-filters { display: flex; flex-wrap: wrap; align-items: flex-end; gap: .85rem; margin-block: .85rem; }
    .my-certificates-filters > div { display: flex; flex-direction: column; gap: .3rem; min-width: 10rem; }
    .my-certificates-filters label { font-size: .85rem; color: var(--text-color-secondary); }
    .my-certificates-count { margin: .5rem 0; color: var(--text-color-secondary); }
    .pagination-busy { pointer-events: none; opacity: .6; }
    .table-scroll { overflow-x: auto; }
    .table-scroll table { width: 100%; border-collapse: collapse; }
    .table-scroll th, .table-scroll td { padding: .55rem .5rem; border-bottom: 1px solid var(--surface-border); text-align: left; }
    .certificate-facts { display: grid; grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr)); gap: .75rem; margin: 0 0 1rem; }
    .certificate-facts dt { color: var(--text-color-secondary); font-size: .85rem; }
    .certificate-facts dd { margin: .15rem 0 0; font-weight: 600; }
    .pdf-preview-frame { display: block; width: 100%; height: 65vh; min-height: 22rem; border: 1px solid var(--surface-border); border-radius: 8px; background: var(--surface-50); }
    .dialog-actions { display: flex; justify-content: flex-end; margin-top: .75rem; }
  `],
})
export class MyCertificatesComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) revision!: number;
  readonly items = signal<MyCertificateItem[]>([]);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly selected = signal<MyCertificateItem | null>(null);
  readonly detailVisible = signal(false);
  readonly previewBusy = signal(false);
  readonly previewError = signal('');
  readonly previewUrl = signal<SafeResourceUrl | null>(null);
  readonly formatDate = (value: string | null) => formatLocalDate(value, true);
  readonly kindOptions = [
    { label: 'Todos los tipos', value: null as 'INDIVIDUAL' | 'GRUPAL' | null },
    { label: 'Individual', value: 'INDIVIDUAL' as const },
    { label: 'Agrupado', value: 'GRUPAL' as const },
  ];
  readonly pageSizes = [10, 20, 50];
  searchTerm = '';
  kindFilter: 'INDIVIDUAL' | 'GRUPAL' | null = null;
  yearFilter: number | null = null;
  page = 0;
  pageSize = 10;
  total = 0;
  private readonly changed = new Subject<void>();
  private readonly previewCancelled = new Subject<void>();
  private readonly refresh = new Subject<void>();
  private previewObjectUrl?: string;
  private previewBlob?: Blob;
  private detailTrigger?: HTMLButtonElement;

  constructor(private readonly service: MyCertificateService, private readonly requests: InternalRequestService,
              private readonly grouped: GroupedCertificateService, private readonly auth: AuthService,
              private readonly destroyRef: DestroyRef, private readonly sanitizer: DomSanitizer,
              @Inject(DOCUMENT) private readonly document: Document) {
    merge(this.refresh, this.requests.registered$.pipe(map(() => 0)),
      this.grouped.generated$.pipe(map(() => 0))).pipe(
      takeUntilDestroyed(destroyRef),
    ).subscribe(() => this.load());
  }

  ngOnChanges(): void {
    this.changed.next();
    this.cancelPreview();
    this.releaseUrl();
    this.detailVisible.set(false);
    this.page = 0;
    this.total = 0;
    this.items.set([]);
    this.load();
  }

  get hasFilters(): boolean {
    return this.kindFilter !== null || !!this.searchTerm.trim() || this.yearFilter !== null;
  }

  get query(): MyCertificateQuery {
    const rawYear = this.yearFilter === null || this.yearFilter === undefined ? null : Number(this.yearFilter);
    const year = rawYear !== null && Number.isInteger(rawYear) && rawYear >= 2000 && rawYear <= 2100 ? rawYear : null;
    return {
      page: this.page, size: this.pageSize, kind: this.kindFilter,
      query: this.searchTerm.trim() || null, year,
    };
  }

  setKindFilter(value: 'INDIVIDUAL' | 'GRUPAL' | null): void {
    this.kindFilter = value;
    this.applyFilters();
  }

  applyFilters(): void {
    if (this.busy()) return;
    this.page = 0;
    this.load();
  }

  clearFilters(): void {
    if (this.busy()) return;
    this.searchTerm = '';
    this.kindFilter = null;
    this.yearFilter = null;
    this.page = 0;
    this.load();
  }

  onPageChange(event: { page?: number; rows?: number }): void {
    if (this.busy()) return;
    const page = event.page ?? 0;
    const size = event.rows && this.pageSizes.includes(event.rows) ? event.rows : this.pageSize;
    if (page === this.page && size === this.pageSize) return;
    this.pageSize = size;
    this.page = page;
    this.load();
  }

  load(): void {
    if (this.busy()) {
      return;
    }
    const revision = this.revision;
    this.busy.set(true);
    this.error.set('');
    const obsolete = this.auth.sessionPermissions$.pipe(filter(session =>
      session?.revision !== revision || !session.permissions.includes(VIEW_OWN_INTERNAL_REQUESTS)));
    this.service.list(this.query).pipe(
      takeUntil(merge(this.changed, obsolete)), takeUntilDestroyed(this.destroyRef),
      finalize(() => this.busy.set(false)),
    ).subscribe({
      next: result => {
        if (result.items.length === 0 && result.totalElements > 0 && this.page > 0) {
          this.page = Math.max(0, result.totalPages - 1);
          this.busy.set(false);
          this.load();
          return;
        }
        this.items.set(result.items);
        this.total = result.totalElements;
      },
      error: (failure: unknown) => {
        const status = httpStatus(failure);
        if (status === 401) this.auth.expireLocalSession(revision);
        if (status === 403) this.auth.revokeLocalPermission(revision, VIEW_OWN_INTERNAL_REQUESTS);
        this.error.set(status === 403 ? 'No tienes permiso para consultar tus certificados.'
          : 'No se pudieron cargar tus certificados. Inténtalo de nuevo.');
      },
    });
  }

  open(item: MyCertificateItem, trigger: HTMLButtonElement): void {
    this.detailTrigger = trigger;
    this.cancelPreview();
    this.releaseUrl();
    this.previewError.set('');
    this.selected.set(item);
    this.detailVisible.set(true);
    if (item.kind === 'GRUPAL') this.loadGroupedPreview(item);
  }

  closeDetail(): void {
    this.cancelPreview();
    this.detailVisible.set(false);
    this.releaseUrl();
  }

  restoreFocus(): void {
    if (this.detailTrigger?.isConnected) this.detailTrigger.focus();
    this.detailTrigger = undefined;
  }

  downloadSelected(): void {
    const item = this.selected();
    if (!this.previewBlob || !item) return;
    const url = URL.createObjectURL(this.previewBlob);
    const anchor = this.document.createElement('a');
    anchor.href = url;
    anchor.download = `${item.identifier}.pdf`;
    this.document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  ngOnDestroy(): void {
    this.cancelPreview();
    this.previewCancelled.complete();
    this.changed.next();
    this.changed.complete();
    this.releaseUrl();
  }

  private cancelPreview(): void {
    this.previewCancelled.next();
    this.previewBusy.set(false);
  }

  private loadGroupedPreview(item: MyCertificateItem): void {
    this.previewBusy.set(true);
    this.groupedPdf(item.id).pipe(
      takeUntil(this.changed), takeUntil(this.previewCancelled), takeUntilDestroyed(this.destroyRef),
      finalize(() => this.previewBusy.set(false)),
    ).subscribe({
      next: blob => {
        this.previewBlob = blob;
        this.previewObjectUrl = URL.createObjectURL(blob);
        this.previewUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.previewObjectUrl)); // NOSONAR: URL blob del PDF propio de la API
      },
      error: () => this.previewError.set('No se pudo preparar la vista previa del certificado.'),
    });
  }

  private groupedPdf(id: number) {
    return this.service.groupedPdf(id).pipe(switchMap(response => this.checkedBlob(response)));
  }

  private checkedBlob(response: HttpResponse<Blob>) {
    const blob = response.body;
    if (response.status !== 200 || !blob || blob.size < 5 || blob.size > 5 * 1_048_576
        || response.headers.get('Content-Type')?.split(';')[0].trim() !== 'application/pdf'
        || blob.type.split(';')[0] !== 'application/pdf') {
      throw new Error('Invalid grouped PDF.');
    }
    return from(blob.slice(0, 5).text()).pipe(map(signature => {
      if (signature !== '%PDF-') throw new Error('Invalid PDF signature.');
      return blob;
    }));
  }

  private releaseUrl(): void {
    if (this.previewObjectUrl) URL.revokeObjectURL(this.previewObjectUrl);
    this.previewObjectUrl = undefined;
    this.previewBlob = undefined;
    this.previewUrl.set(null);
  }
}
