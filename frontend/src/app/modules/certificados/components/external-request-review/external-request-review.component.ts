import { DOCUMENT } from '@angular/common';
import { Component, DestroyRef, EventEmitter, Inject, Input, OnChanges, OnDestroy, Output } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { HttpResponse } from '@angular/common/http';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, from, map, Subject, switchMap, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { REVIEW_ASSIGNED_EXTERNAL_REQUEST, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE } from 'src/app/core/auth/auth.types';
import { ExternalDecision, ExternalResolution, ExternalReviewHistory } from '../../interfaces/external-review.interface';
import { ExternalReviewService } from '../../services/external-review.service';
import { confirmDiscardChanges } from '../module-navigation/navigation-state';

@Component({
  selector: 'app-external-request-review',
  templateUrl: './external-request-review.component.html',
  styleUrls: ['./external-request-review.component.scss'],
})
export class ExternalRequestReviewComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) caseId!: number;
  @Input({ required: true }) requestId!: number;
  @Input({ required: true }) participationId!: number;
  @Input({ required: true }) requestState!: string;
  @Input({ required: true }) caseState!: string;
  @Input() canReview = false;
  @Input() canDownload = false;
  @Output() resolved = new EventEmitter<void>();
  expanded = false;
  closing = false;
  downloadOpen = false;
  busy = false;
  message = '';
  previewUrl: SafeResourceUrl | null = null;
  messageSeverity: 'info' | 'warn' | 'success' | 'error' = 'info';
  history?: ExternalReviewHistory;
  pending?: ExternalDecision;
  readonly form = this.fb.nonNullable.group({
    resolution: this.fb.nonNullable.control<ExternalResolution | ''>('', Validators.required),
    reason: ['', Validators.maxLength(1000)],
  });
  private readonly changed = new Subject<void>();
  private scope = '';
  private revision?: number;
  private permissions: readonly string[] = [];
  private objectUrl?: string;
  private previewObjectUrl?: string;
  private revokeTimer?: ReturnType<typeof setTimeout>;

  constructor(private readonly fb: FormBuilder, private readonly api: ExternalReviewService,
              private readonly auth: AuthService, destroy: DestroyRef, @Inject(DOCUMENT) private readonly document: Document,
              private readonly sanitizer: DomSanitizer) {
    auth.sessionPermissions$.pipe(takeUntilDestroyed(destroy)).subscribe(session => {
      this.changed.next(); this.clear();
      this.revision = session?.revision;
      this.permissions = auth.isLocalMode() ? session?.permissions ?? [] : [];
    });
  }
  get state() { return this.history?.state ?? this.requestState; }
  get decisionInvalid() {
    if (!this.editable || this.pending) return false;
    const resolution = this.form.controls.resolution.value;
    return this.form.invalid || !resolution || (resolution !== 'EMITIR' && !this.form.controls.reason.value.trim());
  }
  get editable() {
    return this.canReview && this.permitted(REVIEW_ASSIGNED_EXTERNAL_REQUEST)
      && this.caseState === 'EN_REVISION' && (this.state === 'REGISTRADA'
        || (this.state === 'EN_REVISION' && !!this.history?.clarification && this.history.reviews.length === 1));
  }
  ngOnChanges() {
    const scope = `${this.caseId}/${this.requestId}`;
    if (scope !== this.scope) { this.changed.next(); this.clear(); this.scope = scope; }
    else if (this.history && this.history.state !== this.requestState && this.expanded && !this.busy) this.open();
    if (this.caseState === 'CERRADO') {
      this.changed.next(); this.pending = undefined; this.busy = false; this.form.disable();
    }
  }
  open() {
    if (!this.canReview || !this.permitted(REVIEW_ASSIGNED_EXTERNAL_REQUEST) || this.busy || this.pending || this.closing) return;
    this.expanded = true; this.busy = true; this.message = '';
    this.api.history(this.caseId, this.requestId).pipe(takeUntil(this.changed)).subscribe({
      next: history => {
        this.history = history; this.busy = false;
        if (this.editable) { this.form.reset(); this.form.enable(); }
      },
      error: error => this.failure(error, REVIEW_ASSIGNED_EXTERNAL_REQUEST),
    });
  }
  closeDialog() {
    if (this.busy || this.pending || !this.expanded) return;
    if (this.editable && this.form.dirty && !confirmDiscardChanges()) return;
    this.expanded = false; this.closing = true;
  }
  private validationMessage(resolution: string | null, reason: string): string {
    if (!resolution) {
      return 'Selecciona una resolución.';
    }
    if (resolution !== 'EMITIR' && !reason.trim()) {
      return 'El motivo es obligatorio para OBSERVAR y NO_EMITIR.';
    }
    return 'Revisa la resolución y el motivo (máximo 1000 caracteres).';
  }

  submit() {
    if (this.busy || this.caseState !== 'EN_REVISION' || !this.canReview || !this.permitted(REVIEW_ASSIGNED_EXTERNAL_REQUEST)) return;
    if (!this.pending) {
      this.form.markAllAsTouched();
      const value = this.form.getRawValue();
      if (!this.editable || this.form.invalid || !value.resolution
          || (value.resolution !== 'EMITIR' && !value.reason.trim())) {
        this.messageSeverity = 'warn';
        this.message = this.validationMessage(value.resolution, value.reason);
        return;
      }
      this.pending = { resolution: value.resolution, reason: value.reason.trim() };
      if (this.state === 'EN_REVISION' && this.history?.clarification)
        this.pending.expectedReviewId = this.history.clarification.observedReviewId;
      this.form.disable();
    }
    this.busy = true; this.message = '';
    this.api.decide(this.caseId, this.requestId, this.pending).pipe(takeUntil(this.changed)).subscribe({
      next: history => {
        this.history = history; this.busy = false; this.pending = undefined;
        if (this.editable) { this.form.reset(); this.form.enable(); }
        this.messageSeverity = 'success'; this.message = 'Decisión registrada correctamente.'; this.resolved.emit();
      },
      error: error => this.failure(error, REVIEW_ASSIGNED_EXTERNAL_REQUEST),
    });
  }
  openPreview() {
    if (this.busy || !this.canDownload || !this.permitted(DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE) || this.state !== 'EMITIDA') return;
    this.busy = true; this.message = '';
    this.api.preview(this.caseId, this.requestId).pipe(
      switchMap(response => this.checkedBlob(response)), takeUntil(this.changed),
      finalize(() => { this.busy = false; }),
    ).subscribe({
      next: blob => {
        this.releasePreviewUrl();
        this.previewObjectUrl = URL.createObjectURL(blob);
        this.previewUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.previewObjectUrl); // NOSONAR: URL blob del PDF propio de la API
        this.downloadOpen = true;
      },
      error: error => {
        if (error.status === 401 || error.status === 403) this.failure(error, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE);
        else {
          this.messageSeverity = 'error';
          this.message = 'No se pudo preparar la vista previa del PDF. Puedes intentarlo de nuevo.';
        }
      },
    });
  }
  closePreview() {
    if (this.busy || !this.downloadOpen) return;
    this.downloadOpen = false; this.releasePreviewUrl();
  }
  download() {
    if (this.busy || !this.canDownload || !this.permitted(DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE) || this.state !== 'EMITIDA') return;
    this.busy = true; this.message = '';
    const requestId = this.requestId;
    this.api.download(this.caseId, requestId).pipe(
      switchMap(response => this.checkedBlob(response)), takeUntil(this.changed),
      finalize(() => { this.busy = false; }),
    ).subscribe({
      next: blob => {
        this.releaseUrl(); this.objectUrl = URL.createObjectURL(blob);
        const anchor = this.document.createElement('a');
        anchor.href = this.objectUrl; anchor.download = `certificado-demostracion-solicitud-${requestId}.pdf`;
        this.document.body.appendChild(anchor); anchor.click(); anchor.remove();
        this.revokeTimer = setTimeout(() => this.releaseUrl(), 1000);
        this.messageSeverity = 'success'; this.message = 'PDF descargado.';
        this.downloadOpen = false; this.releasePreviewUrl();
      },
      error: error => {
        if (error.status === 401 || error.status === 403) this.failure(error, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE);
        else {
          this.messageSeverity = 'error';
          this.message = 'No se pudo descargar el PDF. La emisión confirmada se conserva; puedes reintentar la descarga.';
        }
      },
    });
  }
  ngOnDestroy() { this.changed.next(); this.changed.complete(); this.releaseUrl(); this.releasePreviewUrl(); }
  private permitted(permission: string) { return this.auth.isLocalMode() && this.permissions.includes(permission); }
  private clear() {
    this.busy = false; this.expanded = false; this.downloadOpen = false; this.history = undefined;
    this.pending = undefined; this.message = '';
    this.form.reset(); this.form.enable(); this.releaseUrl(); this.releasePreviewUrl();
  }
  private failure(error: { status?: number; error?: { message?: string } }, permission: string) {
    this.busy = false;
    this.messageSeverity = error.status === 409 || error.status === 400 ? 'warn' : 'error';
    if (error.status === 401 || error.status === 403) {
      const revision = this.revision; this.clear();
      if (revision !== undefined) {
        if (error.status === 401) this.auth.expireLocalSession(revision);
        else this.auth.revokeLocalPermission(revision, permission);
      }
      this.message = 'Tu sesión o permiso ya no permite esta operación.';
      this.messageSeverity = 'error';
    } else if (error.status && error.status >= 400 && error.status < 500) {
      this.pending = undefined; this.form.enable();
      if (error.status === 404) this.history = undefined;
      this.message = error.error?.message || 'No se puede completar esta revisión. Actualiza el detalle.';
    } else this.message = this.pending
      ? 'No se pudo confirmar la decisión. Reintenta sin cambiar resolución ni motivo.'
      : 'No se pudo cargar el historial. Inténtalo de nuevo.';
  }
  private checkedBlob(response: HttpResponse<Blob>) {
    const blob = response.body;
    if (response.status !== 200 || !blob || blob.size < 5 || blob.size > 1_048_576
        || response.headers.get('Content-Type')?.split(';')[0].trim() !== 'application/pdf'
        || blob.type.split(';')[0] !== 'application/pdf') throw new Error('Invalid PDF response.');
    return from(blob.slice(0, 5).text()).pipe(map(signature => {
      if (signature !== '%PDF-') throw new Error('Invalid PDF signature.');
      return blob;
    }));
  }
  private releasePreviewUrl() {
    if (this.previewObjectUrl) URL.revokeObjectURL(this.previewObjectUrl);
    this.previewObjectUrl = undefined; this.previewUrl = null;
  }
  private releaseUrl() {
    if (this.revokeTimer) clearTimeout(this.revokeTimer);
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
    this.revokeTimer = undefined; this.objectUrl = undefined;
  }
}
