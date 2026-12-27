/**
 * Archivo: grouped-certificate.component.ts. Modulo: certificados.
 * Vista previa embebida y descarga final firmada; sin doble clic ni persistencia al cerrar.
 */
import { DOCUMENT } from '@angular/common';
import { HttpResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, EventEmitter, Inject, Input, OnChanges, OnDestroy, Output, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, filter, finalize, from, map, merge, switchMap, takeUntil } from 'rxjs';
import { GENERATE_OWN_GROUPED_CERTIFICATE } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { httpStatus } from '../../models/participation-error';
import { GroupedCertificateService } from '../../services/grouped-certificate.service';

@Component({
  selector: 'app-grouped-certificate',
  template: `
    <button pButton type="button" label="Generar certificado" icon="pi pi-file-pdf"
      [disabled]="busy() || participationIds.length === 0 || participationIds.length > 50"
      (click)="preview()"></button>
    @if (busy() && !modalOpen()) { <p role="status">Preparando vista previa…</p> }
    @if (done()) { <p role="status">Certificado generado. Se ha iniciado la descarga de un único PDF.</p> }
    @if (error() && !modalOpen()) { <p role="alert">{{ error() }}</p> }

    <p-dialog header="Vista previa del certificado" closeAriaLabel="Cerrar vista previa del certificado" styleClass="certificate-dialog" [visible]="modalOpen()"
      [modal]="true" [draggable]="false" [resizable]="false" [blockScroll]="true"
      [closable]="!busy()" [closeOnEscape]="!busy()"
      [style]="{width:'54rem',maxWidth:'calc(100vw - 2rem)'}" [breakpoints]="{'640px':'calc(100vw - 1rem)'}"
      (visibleChange)="!$event && closePreview()">
      <p class="preview-note">La vista previa no emite el certificado. Al descargar se asigna el identificador
        y se adjunta la constancia visual de firma del Director de Investigación.</p>
      @if (previewUrl(); as url) {
        <iframe class="pdf-preview-frame" [src]="url" title="Vista previa del certificado en PDF"></iframe>
      }
      @if (busy() && modalOpen()) { <p role="status">Generando el PDF definitivo…</p> }
      @if (error() && modalOpen()) { <p role="alert">{{ error() }}</p> }
      <ng-template pTemplate="footer">
        <button pButton type="button" label="Cerrar" class="p-button-outlined"
          [disabled]="busy()" (click)="closePreview()"></button>
        <button pButton type="button" label="Descargar PDF" icon="pi pi-download"
          [loading]="busy()" [disabled]="busy() || !previewUrl()" (click)="download()"></button>
      </ng-template>
    </p-dialog>
  `,
  styles: [`
    .preview-note { margin: 0 0 1rem; color: var(--text-color-secondary); font-size: .9rem; }
    .pdf-preview-frame { display: block; width: 100%; height: 70vh; min-height: 26rem; border: 1px solid var(--surface-border); border-radius: 8px; background: var(--surface-50); }
  `],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GroupedCertificateComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) participationIds: readonly number[] = [];
  @Input({ required: true }) revision!: number;
  @Output() readonly busyChange = new EventEmitter<boolean>();
  readonly busy = signal(false);
  readonly done = signal(false);
  readonly error = signal('');
  readonly modalOpen = signal(false);
  readonly previewUrl = signal<SafeResourceUrl | null>(null);
  private readonly changed = new Subject<void>();
  private previewObjectUrl?: string;
  private revokeTimer?: ReturnType<typeof setTimeout>;

  constructor(private readonly service: GroupedCertificateService, private readonly auth: AuthService,
              private readonly destroyRef: DestroyRef, @Inject(DOCUMENT) private readonly document: Document,
              private readonly sanitizer: DomSanitizer,
              @Inject(TECHNICAL_PDF_PREVIEW) private readonly enabled: boolean) {}

  ngOnChanges(): void {
    this.changed.next();
    this.releaseUrl();
    this.modalOpen.set(false);
    this.done.set(false);
    this.error.set('');
  }

  preview(): void {
    if (!this.allowed()) return;
    const revision = this.revision;
    this.busy.set(true);
    this.busyChange.emit(true);
    this.done.set(false);
    this.error.set('');
    const obsolete = this.obsolete(revision);
    this.service.preview(this.participationIds, revision).pipe(
      switchMap(response => this.checkedBlob(response, 5_000_000)),
      takeUntil(merge(this.changed, obsolete)),
      takeUntilDestroyed(this.destroyRef),
      finalize(() => { this.busy.set(false); this.busyChange.emit(false); }),
    ).subscribe({
      next: blob => {
        this.releaseUrl();
        this.previewObjectUrl = URL.createObjectURL(blob);
        this.previewUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.previewObjectUrl)); // NOSONAR: URL blob del PDF propio de la API
        this.modalOpen.set(true);
      },
      error: (failure: unknown) => {
        this.handleError(failure, 'No se pudo preparar la vista previa del certificado. Puedes intentarlo de nuevo.');
      },
    });
  }

  download(): void {
    if (!this.allowed() || !this.modalOpen() || !this.previewUrl()) return;
    const revision = this.revision;
    this.busy.set(true);
    this.busyChange.emit(true);
    this.done.set(false);
    this.error.set('');
    const obsolete = this.obsolete(revision);
    this.service.generate(this.participationIds, revision).pipe(
      switchMap(response => this.checkedBlob(response, 5_000_000)),
      takeUntil(merge(this.changed, obsolete)),
      takeUntilDestroyed(this.destroyRef),
      finalize(() => { this.busy.set(false); this.busyChange.emit(false); }),
    ).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const anchor = this.document.createElement('a');
        anchor.href = url;
        anchor.download = 'certificado-participaciones.pdf';
        this.document.body.appendChild(anchor);
        anchor.click();
        anchor.remove();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
        this.done.set(true);
        this.releaseUrl();
        this.modalOpen.set(false);
      },
      error: (failure: unknown) => {
        this.handleError(failure, 'No se pudo generar el certificado. Puedes reintentar con la misma selección sin duplicarlo.');
      },
    });
  }

  closePreview(): void {
    if (this.busy()) return;
    this.releaseUrl();
    this.modalOpen.set(false);
    this.error.set('');
  }

  ngOnDestroy(): void {
    this.changed.next();
    this.changed.complete();
    this.releaseUrl();
  }

  private allowed(): boolean {
    return this.enabled && !this.busy() && this.auth.isLocalMode()
      && this.auth.hasPermission(GENERATE_OWN_GROUPED_CERTIFICATE)
      && this.participationIds.length > 0 && this.participationIds.length <= 50
      && new Set(this.participationIds).size === this.participationIds.length;
  }

  private obsolete(revision: number) {
    return this.auth.sessionPermissions$.pipe(filter(session =>
      session?.revision !== revision || !session.permissions.includes(GENERATE_OWN_GROUPED_CERTIFICATE)));
  }

  private handleError(failure: unknown, fallback: string): void {
    const status = httpStatus(failure);
    if (status === 401) this.auth.expireLocalSession(this.revision);
    else if (status === 403) this.auth.revokeLocalPermission(this.revision, GENERATE_OWN_GROUPED_CERTIFICATE);
    this.error.set(status === 404 ? 'Una participación ya no está disponible. Revisa tu selección.' : fallback);
  }

  private checkedBlob(response: HttpResponse<Blob>, limit: number) {
    const blob = response.body;
    if (response.status !== 200 || !blob || blob.size < 5 || blob.size > limit
        || response.headers.get('Content-Type')?.split(';')[0].trim() !== 'application/pdf'
        || blob.type.split(';')[0] !== 'application/pdf') throw new Error('Invalid grouped PDF.');
    return from(blob.slice(0, 5).text()).pipe(map(signature => {
      if (signature !== '%PDF-') throw new Error('Invalid PDF signature.');
      return blob;
    }));
  }

  private releaseUrl(): void {
    if (this.revokeTimer) clearTimeout(this.revokeTimer);
    if (this.previewObjectUrl) URL.revokeObjectURL(this.previewObjectUrl);
    this.previewObjectUrl = undefined;
    this.revokeTimer = undefined;
    this.previewUrl.set(null);
  }
}
