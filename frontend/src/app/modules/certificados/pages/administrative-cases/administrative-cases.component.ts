import { Component, DestroyRef, Inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { combineLatest, forkJoin, of, Subject, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { VIEW_EXTERNAL_CASES, VIEW_ASSIGNED_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE, START_ASSIGNED_EXTERNAL_CASE,
  REVIEW_ASSIGNED_EXTERNAL_REQUEST, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE,
  REGISTER_EXTERNAL_CLARIFICATION, CLOSE_ASSIGNED_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { AdministrativeCaseDetail, AdministrativeCasePage, CaseAnalyst } from '../../interfaces/administrative-case.interface';
import { AdministrativeCaseService } from '../../services/administrative-case.service';

@Component({
  selector: 'app-administrative-cases',
  templateUrl: './administrative-cases.component.html',
  styleUrls: ['./administrative-cases.component.scss'],
})
export class AdministrativeCasesComponent {
  allowed = false;
  director = false;
  canAssign = false;
  canStart = false;
  canReview = false;
  canDownload = false;
  canClarify = false;
  canClose = false;
  closeVisible = false;
  closeClosing = false;
  busy = false;
  message = '';
  detail?: AdministrativeCaseDetail;
  cases?: AdministrativeCasePage;
  analysts: CaseAnalyst[] = [];
  readonly analyst = new FormControl<number | null>(null);
  page = 0;
  readonly size = 20;
  private caseId?: number;
  private revision?: number;
  private readonly cancelled = new Subject<void>();
  pending?: { kind: 'assign'; analystId: number } | { kind: 'start' } | { kind: 'close' };

  constructor(private readonly api: AdministrativeCaseService, private readonly auth: AuthService,
              private readonly route: ActivatedRoute, private readonly router: Router, destroy: DestroyRef,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly demonstration: boolean) {
    combineLatest([auth.sessionPermissions$, route.paramMap]).pipe(takeUntilDestroyed(destroy)).subscribe(([session, params]) => {
      this.cancelled.next();
      this.clear(); this.page = 0; this.revision = session?.revision;
      const permissions = auth.isLocalMode() ? session?.permissions ?? [] : [];
      this.director = permissions.includes(VIEW_EXTERNAL_CASES);
      this.allowed = this.director || permissions.includes(VIEW_ASSIGNED_EXTERNAL_CASES);
      this.canAssign = this.director && permissions.includes(ASSIGN_EXTERNAL_CASE);
      this.canStart = !this.director && permissions.includes(START_ASSIGNED_EXTERNAL_CASE);
      this.canReview = this.demonstration && !this.director && permissions.includes(REVIEW_ASSIGNED_EXTERNAL_REQUEST);
      this.canDownload = this.demonstration && !this.director && permissions.includes(DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE);
      this.canClarify = this.demonstration && !this.director && permissions.includes(REGISTER_EXTERNAL_CLARIFICATION);
      this.canClose = this.demonstration && !this.director && permissions.includes(CLOSE_ASSIGNED_EXTERNAL_CASE);
      const raw = params.get('caseId');
      this.caseId = raw && /^[1-9]\d*$/.test(raw) && Number.isSafeInteger(Number(raw)) ? Number(raw) : undefined;
      if (raw && !this.caseId) { this.message = 'El identificador del caso no es válido.'; return; }
      if (this.allowed) this.load();
    });
    destroy.onDestroy(() => { this.cancelled.next(); this.cancelled.complete(); });
  }
  load() {
    if (!this.allowed || this.busy || this.pending) return;
    this.busy = true; this.message = ''; this.analyst.disable({ emitEvent: false });
    forkJoin({
      cases: this.api.list(this.page, this.size),
      analysts: this.canAssign ? this.api.analysts() : of([] as CaseAnalyst[]),
      detail: this.caseId ? this.api.detail(this.caseId) : of(undefined),
    }).pipe(takeUntil(this.cancelled)).subscribe({
      next: result => {
        this.cases = result.cases; this.analysts = result.analysts; this.detail = result.detail;
        this.busy = false; this.analyst.reset(null); this.updateSelector();
      },
      error: error => this.failure(error, this.director ? VIEW_EXTERNAL_CASES : VIEW_ASSIGNED_EXTERNAL_CASES),
    });
  }
  open(caseId?: number) {
    if (this.busy || this.pending) return;
    void this.router.navigate(caseId ? ['/certificados/casos', caseId] : ['/certificados/casos']);
  }
  paginate(delta: number) {
    if (this.busy || this.pending || !this.cases) return;
    const page = this.page + delta;
    if (page < 0 || page * this.size >= this.cases.totalElements) return;
    this.page = page; this.load();
  }
  assign() {
    if (!this.allowed || !this.canAssign || !this.detail || this.busy) return;
    if (!this.pending) {
      if (this.detail.caseInfo.state !== 'RECIBIDO' || !this.analysts.some(item => item.personId === this.analyst.value)) return;
      this.pending = { kind: 'assign', analystId: this.analyst.value! };
    }
    if (this.pending.kind !== 'assign') return;
    this.busy = true; this.message = ''; this.analyst.disable({ emitEvent: false });
    this.api.assign(this.detail.caseInfo.caseId, this.pending.analystId).pipe(takeUntil(this.cancelled)).subscribe({
      next: result => this.confirm(result, 'Caso asignado correctamente.'),
      error: error => this.failure(error, ASSIGN_EXTERNAL_CASE),
    });
  }
  start() {
    if (!this.allowed || !this.canStart || !this.detail || this.busy) return;
    if ((this.pending && this.pending.kind !== 'start') || (!this.pending && this.detail.caseInfo.state !== 'ASIGNADO')) return;
    this.pending = { kind: 'start' }; this.busy = true; this.message = '';
    this.api.start(this.detail.caseInfo.caseId).pipe(takeUntil(this.cancelled)).subscribe({
      next: result => this.confirm(result, 'Atención iniciada correctamente.'),
      error: error => this.failure(error, START_ASSIGNED_EXTERNAL_CASE),
    });
  }
  get closeReady() {
    return this.canClose && this.detail?.caseInfo.state === 'EN_REVISION' && !!this.detail.requests.length
      && this.detail.requests.every(request => ['EMITIDA', 'DENEGADA', 'CERRADA_SIN_EMISION'].includes(request.state));
  }
  requestClose() {
    if (!this.closeReady || this.busy || this.closeClosing || this.closeVisible) return;
    this.closeVisible = true;
  }
  cancelClose() {
    if (this.busy || this.pending || !this.closeVisible) return;
    this.closeVisible = false; this.closeClosing = true;
  }
  close() {
    if (!this.allowed || !this.canClose || !this.detail || this.busy
      || (this.pending && this.pending.kind !== 'close') || (!this.pending && !this.closeReady)) return;
    this.pending = { kind: 'close' }; this.busy = true; this.message = '';
    this.api.close(this.detail.caseInfo.caseId).pipe(takeUntil(this.cancelled)).subscribe({
      next: result => {
        this.confirm(result, 'Caso cerrado correctamente. Sus consultas y PDF continúan disponibles.');
        if (this.closeVisible) { this.closeVisible = false; this.closeClosing = true; }
      },
      error: error => this.failure(error, CLOSE_ASSIGNED_EXTERNAL_CASE),
    });
  }
  private confirm(detail: AdministrativeCaseDetail, message: string) {
    this.detail = detail; this.pending = undefined; this.busy = false; this.message = message;
    if (this.cases) this.cases = { ...this.cases,
      content: this.cases.content.map(item => item.caseId === detail.caseInfo.caseId ? detail.caseInfo : item) };
    this.updateSelector();
  }
  private updateSelector() {
    if (this.canAssign && this.detail?.caseInfo.state === 'RECIBIDO' && !this.pending) this.analyst.enable({ emitEvent: false });
    else this.analyst.disable({ emitEvent: false });
  }
  private clear() {
    this.closeVisible = false;
    this.busy = false; this.pending = undefined; this.detail = undefined; this.cases = undefined;
    this.analysts = []; this.message = ''; this.analyst.reset(null); this.analyst.disable({ emitEvent: false });
  }
  private failure(error: { status?: number; error?: { message?: string } }, permission: string) {
    this.busy = false;
    if (error.status === 401 || error.status === 403) {
      const revision = this.revision; this.clear(); this.allowed = false;
      if (revision !== undefined) {
        if (error.status === 401) this.auth.expireLocalSession(revision);
        else this.auth.revokeLocalPermission(revision, permission);
      }
      this.message = 'Tu sesión o permiso ya no permite esta operación.';
    } else if (error.status && error.status >= 400 && error.status < 500) {
      this.pending = undefined;
      if (error.status === 404) this.detail = undefined;
      this.message = error.error?.message || 'No se encontró un caso disponible para este usuario.';
      this.updateSelector();
    } else {
      this.message = this.pending
        ? 'No se pudo confirmar la operación. Reintenta la misma acción; las fechas confirmadas no cambiarán.'
        : 'No se pudo cargar la bandeja. Inténtalo de nuevo.';
    }
  }
}
