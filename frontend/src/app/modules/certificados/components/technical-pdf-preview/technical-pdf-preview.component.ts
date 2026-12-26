/**
 * Archivo: technical-pdf-preview.component.ts. Modulo: certificados.
 * Descarga Blob tecnico del servicio existente, solo en el laboratorio sintetico.
 * Cancela al cambiar solicitud/sesion, evita doble envio y libera la URL temporal.
 */
import { DOCUMENT } from '@angular/common';
import { HttpResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, Inject, Input, OnChanges, OnDestroy, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, filter, finalize, from, map, merge, switchMap, takeUntil } from 'rxjs';
import { VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { httpStatus } from '../../models/participation-error';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { InternalRequestService } from '../../services/internal-request.service';

@Component({
  selector: 'app-technical-pdf-preview',
  template: `
    <section aria-label="Descarga del certificado">
      <button pButton type="button" label="Descargar PDF"
        [disabled]="busy()" (click)="download()"></button>
      @if (busy()) { <p role="status">Preparando PDF…</p> }
      @if (downloaded()) { <p role="status">PDF descargado.</p> }
      @if (error()) { <p role="alert">{{ error() }}</p> }
    </section>`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TechnicalPdfPreviewComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) requestId!: number;
  @Input({ required: true }) revision!: number;
  readonly busy = signal(false);
  readonly downloaded = signal(false);
  readonly error = signal('');
  private readonly changed = new Subject<void>();
  private objectUrl?: string;
  private revokeTimer?: ReturnType<typeof setTimeout>;

  constructor(private readonly requests: InternalRequestService, private readonly auth: AuthService,
              private readonly destroyRef: DestroyRef, @Inject(DOCUMENT) private readonly document: Document,
              @Inject(TECHNICAL_PDF_PREVIEW) private readonly enabled: boolean) {}

  ngOnChanges(): void {
    this.changed.next();
    this.releaseUrl();
    this.downloaded.set(false);
    this.error.set('');
  }

  download(): void {
    if (!this.enabled || this.busy() || !Number.isSafeInteger(this.requestId) || this.requestId <= 0
        || !this.auth.isLocalMode() || !this.auth.hasPermission(VIEW_OWN_INTERNAL_REQUESTS)) return;
    const id = this.requestId, revision = this.revision;
    this.busy.set(true);
    this.downloaded.set(false);
    this.error.set('');
    const obsolete = this.auth.sessionPermissions$.pipe(filter(session =>
      session?.revision !== revision || !session.permissions.includes(VIEW_OWN_INTERNAL_REQUESTS)));
    this.requests.technicalPreview(id).pipe(
      switchMap(response => this.checkedBlob(response)),
      takeUntil(merge(this.changed, obsolete)),
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.busy.set(false)),
    ).subscribe({
      next: blob => {
        this.releaseUrl();
        this.objectUrl = URL.createObjectURL(blob);
        const anchor = this.document.createElement('a');
        anchor.href = this.objectUrl;
        // No utilizar identificadores libres ni Content-Disposition como ruta local.
        anchor.download = `vista-previa-tecnica-solicitud-${id}.pdf`;
        this.document.body.appendChild(anchor);
        anchor.click();
        anchor.remove();
        this.downloaded.set(true);
        this.revokeTimer = setTimeout(() => this.releaseUrl(), 1000);
      },
      error: (error: unknown) => {
        if (httpStatus(error) === 401) this.auth.expireLocalSession(revision);
        else if (httpStatus(error) === 403) this.auth.revokeLocalPermission(revision, VIEW_OWN_INTERNAL_REQUESTS);
        this.error.set('No se pudo descargar el PDF. Puedes volver a intentarlo.');
      },
    });
  }

  ngOnDestroy(): void {
    this.changed.next();
    this.changed.complete();
    this.releaseUrl();
  }

  private checkedBlob(response: HttpResponse<Blob>) {
    const blob = response.body;
    if (response.status !== 200 || !blob || blob.size < 5 || blob.size > 1_048_576
        || response.headers.get('Content-Type')?.split(';')[0].trim() !== 'application/pdf'
        || blob.type.split(';')[0] !== 'application/pdf') {
      throw new Error('Invalid technical PDF response.');
    }
    return from(blob.slice(0, 5).text()).pipe(map(signature => {
      if (signature !== '%PDF-') throw new Error('Invalid technical PDF signature.');
      return blob;
    }));
  }

  private releaseUrl(): void {
    if (this.revokeTimer) clearTimeout(this.revokeTimer);
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
    this.objectUrl = undefined;
    this.revokeTimer = undefined;
  }
}
