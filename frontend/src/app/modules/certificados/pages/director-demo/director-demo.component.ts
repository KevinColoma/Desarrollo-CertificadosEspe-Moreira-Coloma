/**
 * Archivo: director-demo.component.ts. Modulo: certificados.
 * Dashboard H2, revisión previa a la firma y confirmación estable con reintento.
 */
import { HttpResponse } from '@angular/common/http';
import { Component, DestroyRef, Inject, OnDestroy } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, combineLatest, finalize, from, map, switchMap, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { CONFIRM_EXTERNAL_SIGNATURE, VIEW_DIRECTOR_DASHBOARD } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import {
  DirectorDashboard, PendingDetail, PendingSignature, PendingSignaturePage, SignatureReceipt,
} from '../../interfaces/director-demo.interface';
import { DirectorDemoService } from '../../services/director-demo.service';

@Component({
  selector: 'app-director-demo',
  templateUrl: './director-demo.component.html',
  styleUrls: ['./director-demo.component.scss'],
})
export class DirectorDemoComponent implements OnDestroy {
  dashboard?: DirectorDashboard;
  signatures?: PendingSignaturePage;
  receipt?: SignatureReceipt;
  selected?: PendingSignature;
  detail?: PendingDetail;
  previewUrl: SafeResourceUrl | null = null;
  detailLoading = false;
  previewLoading = false;
  mode = 'dashboard';
  allowed = false;
  busy = false;
  sending = false;
  visible = false;
  closing = false;
  retrying = false;
  message = '';
  dialogMessage = '';
  page = 0;
  private revision?: number;
  private readonly changed = new Subject<void>();
  private previewObjectUrl?: string;

  constructor(private readonly api: DirectorDemoService, private readonly auth: AuthService,
              route: ActivatedRoute, destroy: DestroyRef, private readonly sanitizer: DomSanitizer,
              @Inject(TECHNICAL_PDF_PREVIEW) enabled: boolean) {
    combineLatest([auth.sessionPermissions$, route.data]).pipe(takeUntilDestroyed(destroy)).subscribe(([session, data]) => {
      this.changed.next(); this.dashboard = undefined; this.signatures = undefined; this.selected = undefined;
      this.detail = undefined; this.releasePreviewUrl(); this.receipt = undefined; this.busy = false;
      this.sending = false; this.visible = false; this.retrying = false; this.closing = false;
      this.message = ''; this.dialogMessage = ''; this.page = 0; this.detailLoading = false; this.previewLoading = false;
      this.revision = session?.revision; this.mode = data['mode'] ?? 'dashboard';
      this.allowed = enabled && auth.isLocalMode() && !!session?.permissions.includes(this.permission);
      if (this.allowed) this.load();
    });
    destroy.onDestroy(() => { this.changed.next(); this.changed.complete(); this.releasePreviewUrl(); });
  }
  private get permission() { return this.mode === 'dashboard' ? VIEW_DIRECTOR_DASHBOARD : CONFIRM_EXTERNAL_SIGNATURE; }
  // Paleta estable entre temas; solo se derivan proporciones de los conteos del backend.
  get departmentSegments() {
    const colors = ['#198754', '#3b82f6', '#d97706', '#8b5cf6', '#0891b2'];
    const total = this.dashboard?.totalProjects ?? 0;
    let offset = 0;
    return (this.dashboard?.departments ?? []).map((item, index) => {
      const percentage = total > 0 ? item.projects / total * 100 : 0;
      const point = (value: number) => {
        const angle = value / 100 * Math.PI * 2;
        return `${60 + 48 * Math.cos(angle)} ${60 + 48 * Math.sin(angle)}`;
      };
      // Arcos continuos: evita artefactos de rasterizado de circulos con guiones en movil.
      let path = '';
      if (percentage >= 100) {
        path = 'M108 60 A48 48 0 1 1 12 60 A48 48 0 1 1 108 60';
      } else if (percentage > 0) {
        const largeArc = percentage > 50 ? 1 : 0;
        path = `M${point(offset)} A48 48 0 ${largeArc} 1 ${point(offset + percentage)}`;
      }
      const segment = { ...item, percentage, offset, path, color: colors[index % colors.length] };
      offset += percentage;
      return segment;
    });
  }
  load() {
    if (!this.allowed || this.busy || this.visible || this.closing || this.retrying) return;
    this.busy = true; this.message = '';
    if (this.mode === 'dashboard') {
      this.api.dashboard().pipe(takeUntil(this.changed)).subscribe({
        next: value => { this.dashboard = value; this.busy = false; },
        error: error => this.failure(error, false),
      });
    } else {
      this.api.pending(this.page).pipe(takeUntil(this.changed)).subscribe({
        next: value => { this.signatures = value; this.busy = false; },
        error: error => this.failure(error, false),
      });
    }
  }
  paginate(delta: number) {
    if (!this.signatures || this.busy || this.visible || this.closing || this.retrying) return;
    const page = this.page + delta;
    if (page < 0 || page * this.signatures.size >= this.signatures.totalElements) return;
    this.page = page; this.load();
  }
  open(item: PendingSignature) {
    if (!this.allowed || this.mode !== 'signatures' || this.busy || this.visible || this.closing || this.sending) return;
    this.selected = { ...item }; this.receipt = undefined; this.dialogMessage = ''; this.detail = undefined;
    this.releasePreviewUrl(); this.visible = true;
    this.loadDetail(item);
  }
  private loadDetail(item: PendingSignature) {
    this.detailLoading = true; this.previewLoading = true;
    this.api.pendingDetail(item.caseId, item.requestId).pipe(takeUntil(this.changed)).subscribe({
      next: detail => { this.detail = detail; this.detailLoading = false; },
      error: error => { this.detailLoading = false; this.failure(error, true); },
    });
    this.api.previewPending(item.caseId, item.requestId).pipe(
      switchMap(response => this.checkedBlob(response)),
      takeUntil(this.changed),
      finalize(() => { this.previewLoading = false; }),
    ).subscribe({
      next: blob => {
        this.releasePreviewUrl();
        this.previewObjectUrl = URL.createObjectURL(blob);
        this.previewUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.previewObjectUrl); // NOSONAR: URL blob del PDF propio de la API
      },
      error: error => {
        if (error.status === 401 || error.status === 403) this.failure(error, true);
        else this.dialogMessage = 'No se pudo cargar la vista previa del certificado. Puedes revisar los datos y confirmar la firma.';
      },
    });
  }
  confirm() {
    if (!this.allowed || this.mode !== 'signatures' || !this.selected || this.sending || this.receipt
        || !this.visible || this.detailLoading || !this.detail) return;
    this.sending = true; this.retrying = true; this.dialogMessage = '';
    this.api.confirm(this.selected).pipe(takeUntil(this.changed)).subscribe({
      next: receipt => {
        this.receipt = receipt; this.sending = false; this.retrying = false;
        this.dialogMessage = 'Firma simulada confirmada. El PDF ya está disponible para el analista.';
      },
      error: error => this.failure(error, true),
    });
  }
  close() {
    if (this.sending || this.retrying || !this.visible) return;
    this.visible = false; this.closing = true;
  }
  hidden() {
    this.closing = false; this.selected = undefined; this.detail = undefined; this.detailLoading = false;
    this.releasePreviewUrl();
    if (this.receipt) { this.receipt = undefined; this.load(); }
  }
  categoryLabel(category: string) {
    return ({ PROYECTO: 'Proyecto', LIBRO: 'Libro', PUBLICACION: 'Publicación (artículo)',
      GRUPO: 'Grupo de investigación', RED: 'Red de investigación' } as Record<string, string>)[category] ?? category;
  }
  ngOnDestroy(): void { this.releasePreviewUrl(); }
  private checkedBlob(response: HttpResponse<Blob>) {
    const blob = response.body;
    if (response.status !== 200 || !blob || blob.size < 5 || blob.size > 5_048_576
        || response.headers.get('Content-Type')?.split(';')[0].trim() !== 'application/pdf'
        || blob.type.split(';')[0] !== 'application/pdf') throw new Error('Invalid preview PDF.');
    return from(blob.slice(0, 5).text()).pipe(map(signature => {
      if (signature !== '%PDF-') throw new Error('Invalid preview PDF signature.');
      return blob;
    }));
  }
  private releasePreviewUrl() {
    if (this.previewObjectUrl) URL.revokeObjectURL(this.previewObjectUrl);
    this.previewObjectUrl = undefined; this.previewUrl = null;
  }
  private failure(error: { status?: number; error?: { message?: string } }, dialog: boolean) {
    this.busy = false; this.sending = false;
    let message = error.error?.message || (dialog
      ? 'No se pudo confirmar la respuesta. Reintenta la misma firma; no se duplicará la emisión.'
      : 'No se pudo cargar la información. Usa Actualizar para reintentar.');
    if (error.status && error.status >= 400 && error.status < 500) this.retrying = false;
    if (error.status === 401 || error.status === 403) {
      this.allowed = false; this.visible = false; this.selected = undefined; this.detail = undefined;
      this.releasePreviewUrl();
      this.dashboard = undefined; this.signatures = undefined; this.receipt = undefined;
      if (this.revision !== undefined) {
        if (error.status === 401) this.auth.expireLocalSession(this.revision);
        else this.auth.revokeLocalPermission(this.revision, this.permission);
      }
      message = 'Tu sesión o permiso ya no permite esta operación.';
    }
    if (dialog && this.allowed) this.dialogMessage = message; else this.message = message;
  }
}
