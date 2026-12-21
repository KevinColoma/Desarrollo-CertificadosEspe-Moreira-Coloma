/**
 * Archivo: director-demo.component.ts. Modulo: certificados.
 * Dashboard y bandeja H2 con confirmacion estable, reintento y aislamiento de sesion.
 */
import { Component, DestroyRef, Inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { combineLatest, Subject, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { CONFIRM_EXTERNAL_SIGNATURE, VIEW_DIRECTOR_DASHBOARD } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { DirectorDashboard, PendingSignature, PendingSignaturePage, SignatureReceipt } from '../../interfaces/director-demo.interface';
import { DirectorDemoService } from '../../services/director-demo.service';

@Component({
  selector: 'app-director-demo',
  templateUrl: './director-demo.component.html',
  styleUrls: ['./director-demo.component.scss'],
})
export class DirectorDemoComponent {
  dashboard?: DirectorDashboard;
  signatures?: PendingSignaturePage;
  receipt?: SignatureReceipt;
  selected?: PendingSignature;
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

  constructor(private readonly api: DirectorDemoService, private readonly auth: AuthService,
              route: ActivatedRoute, destroy: DestroyRef, @Inject(TECHNICAL_PDF_PREVIEW) enabled: boolean) {
    combineLatest([auth.sessionPermissions$, route.data]).pipe(takeUntilDestroyed(destroy)).subscribe(([session, data]) => {
      this.changed.next(); this.dashboard = undefined; this.signatures = undefined; this.selected = undefined;
      this.receipt = undefined; this.busy = false; this.sending = false; this.visible = false;
      this.retrying = false; this.closing = false; this.message = ''; this.dialogMessage = ''; this.page = 0;
      this.revision = session?.revision; this.mode = data['mode'] ?? 'dashboard';
      this.allowed = enabled && auth.isMockMode() && !!session?.permissions.includes(this.permission);
      if (this.allowed) this.load();
    });
    destroy.onDestroy(() => { this.changed.next(); this.changed.complete(); });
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
      const path = percentage >= 100 ? 'M108 60 A48 48 0 1 1 12 60 A48 48 0 1 1 108 60'
        : percentage > 0 ? `M${point(offset)} A48 48 0 ${percentage > 50 ? 1 : 0} 1 ${point(offset + percentage)}` : '';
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
    this.selected = { ...item }; this.receipt = undefined; this.dialogMessage = ''; this.visible = true;
  }
  confirm() {
    if (!this.allowed || this.mode !== 'signatures' || !this.selected || this.sending || this.receipt || !this.visible) return;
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
    this.closing = false; this.selected = undefined;
    if (this.receipt) { this.receipt = undefined; this.load(); }
  }
  private failure(error: { status?: number; error?: { message?: string } }, dialog: boolean) {
    this.busy = false; this.sending = false;
    let message = error.error?.message || (dialog
      ? 'No se pudo confirmar la respuesta. Reintenta la misma firma; no se duplicará la emisión.'
      : 'No se pudo cargar la información. Usa Actualizar para reintentar.');
    if (error.status && error.status >= 400 && error.status < 500) this.retrying = false;
    if (error.status === 401 || error.status === 403) {
      this.allowed = false; this.visible = false; this.selected = undefined;
      this.dashboard = undefined; this.signatures = undefined; this.receipt = undefined;
      if (this.revision !== undefined) {
        if (error.status === 401) this.auth.expireMockSession(this.revision);
        else this.auth.revokeMockPermission(this.revision, this.permission);
      }
      message = 'Tu sesión o permiso ya no permite esta operación.';
    }
    if (dialog && this.allowed) this.dialogMessage = message; else this.message = message;
  }
}
