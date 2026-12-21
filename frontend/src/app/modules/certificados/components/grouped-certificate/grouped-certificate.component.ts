/**
 * Archivo: grouped-certificate.component.ts. Modulo: certificados.
 * Accion directa protegida frente a doble clic, cambios de seleccion y de sesion.
 */
import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, EventEmitter, Inject, Input, OnChanges, OnDestroy, Output, signal } from '@angular/core';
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
      (click)="generate()"></button>
    @if (busy()) { <p role="status">Generando un único documento…</p> }
    @if (done()) { <p role="status">Certificado generado. Se ha iniciado la descarga de un único PDF.</p> }
    @if (error()) { <p role="alert">{{ error() }}</p> }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GroupedCertificateComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) participationIds: readonly number[] = [];
  @Input({ required: true }) revision!: number;
  @Output() readonly busyChange = new EventEmitter<boolean>();
  readonly busy = signal(false);
  readonly done = signal(false);
  readonly error = signal('');
  private readonly changed = new Subject<void>();
  private objectUrl?: string;
  private revokeTimer?: ReturnType<typeof setTimeout>;

  constructor(private readonly service: GroupedCertificateService, private readonly auth: AuthService,
              private readonly destroyRef: DestroyRef, @Inject(DOCUMENT) private readonly document: Document,
              @Inject(TECHNICAL_PDF_PREVIEW) private readonly enabled: boolean) {}

  ngOnChanges(): void {
    this.changed.next();
    this.releaseUrl();
    this.done.set(false);
    this.error.set('');
  }

  generate(): void {
    if (!this.enabled || this.busy() || !this.auth.isMockMode()
        || !this.auth.hasPermission(GENERATE_OWN_GROUPED_CERTIFICATE)
        || !this.participationIds.length || this.participationIds.length > 50
        || new Set(this.participationIds).size !== this.participationIds.length) return;
    const revision = this.revision;
    this.busy.set(true);
    this.busyChange.emit(true);
    this.done.set(false);
    this.error.set('');
    const obsolete = this.auth.sessionPermissions$.pipe(filter(session =>
      session?.revision !== revision || !session.permissions.includes(GENERATE_OWN_GROUPED_CERTIFICATE)));
    this.service.generate(this.participationIds, revision).pipe(
      switchMap(response => {
        const blob = response.body;
        if (response.status !== 200 || !blob || blob.size < 5 || blob.size > 5 * 1_048_576
            || response.headers.get('Content-Type')?.split(';')[0].trim() !== 'application/pdf'
            || blob.type.split(';')[0] !== 'application/pdf') throw new Error('Invalid grouped PDF.');
        return from(blob.slice(0, 5).text()).pipe(map(signature => {
          if (signature !== '%PDF-') throw new Error('Invalid PDF signature.');
          return blob;
        }));
      }),
      takeUntil(merge(this.changed, obsolete)),
      takeUntilDestroyed(this.destroyRef),
      finalize(() => { this.busy.set(false); this.busyChange.emit(false); }),
    ).subscribe({
      next: blob => {
        this.releaseUrl();
        this.objectUrl = URL.createObjectURL(blob);
        const anchor = this.document.createElement('a');
        anchor.href = this.objectUrl;
        anchor.download = 'certificado-participaciones.pdf';
        this.document.body.appendChild(anchor);
        anchor.click();
        anchor.remove();
        this.done.set(true);
        this.revokeTimer = setTimeout(() => this.releaseUrl(), 1000);
      },
      error: (failure: unknown) => {
        const status = httpStatus(failure);
        if (status === 401) this.auth.expireMockSession(revision);
        else if (status === 403) this.auth.revokeMockPermission(revision, GENERATE_OWN_GROUPED_CERTIFICATE);
        this.error.set(status === 404 ? 'Una participación ya no está disponible. Revisa tu selección.'
          : 'No se pudo generar el certificado. Puedes reintentar con la misma selección sin duplicarlo.');
      },
    });
  }

  ngOnDestroy(): void {
    this.changed.next();
    this.changed.complete();
    this.releaseUrl();
  }

  private releaseUrl(): void {
    if (this.revokeTimer) clearTimeout(this.revokeTimer);
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
    this.objectUrl = undefined;
    this.revokeTimer = undefined;
  }
}
