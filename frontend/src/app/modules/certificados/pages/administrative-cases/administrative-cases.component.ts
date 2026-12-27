import { Component, DestroyRef, Inject } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { combineLatest, forkJoin, of, Subject, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { SessionPermissions, VIEW_EXTERNAL_CASES, VIEW_ASSIGNED_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE,
  START_ASSIGNED_EXTERNAL_CASE, REVIEW_ASSIGNED_EXTERNAL_REQUEST, DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE,
  REGISTER_EXTERNAL_CLARIFICATION, CLOSE_ASSIGNED_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { AdministrativeCaseDetail, AdministrativeCaseFilters, AdministrativeCasePage, CaseAnalyst }
  from '../../interfaces/administrative-case.interface';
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
  detailVisible = false;
  detailLoading = false;
  busy = false;
  message = '';
  detail?: AdministrativeCaseDetail;
  cases?: AdministrativeCasePage;
  analysts: CaseAnalyst[] = [];
  readonly analyst = new FormControl<number | null>(null);
  readonly pageSizes = [10, 20, 50];
  readonly stateOptions = [
    { label: 'Todos los estados', value: null as string | null },
    { label: 'Recibido', value: 'RECIBIDO' as string | null },
    { label: 'Asignado', value: 'ASIGNADO' as string | null },
    { label: 'En revisión', value: 'EN_REVISION' as string | null },
    { label: 'Cerrado', value: 'CERRADO' as string | null },
  ];
  analystFilterOptions: { personId: number | null; name: string }[] = [
    { personId: null, name: 'Todos los analistas' },
  ];
  readonly filterForm = new FormGroup({
    query: new FormControl<string>('', { nonNullable: true }),
    state: new FormControl<string | null>(null),
    analystId: new FormControl<number | null>(null),
    from: new FormControl<string>('', { nonNullable: true }),
    to: new FormControl<string>('', { nonNullable: true }),
  });
  page = 0;
  size = 20;
  private caseId?: number;
  private revision?: number;
  private sessionRevision?: number;
  private detailTrigger?: HTMLButtonElement;
  private readonly cancelled = new Subject<void>();
  pending?: { kind: 'assign'; analystId: number } | { kind: 'start' } | { kind: 'close' };

  constructor(private readonly api: AdministrativeCaseService, private readonly auth: AuthService,
              private readonly route: ActivatedRoute, private readonly router: Router, destroy: DestroyRef,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly demonstration: boolean) {
    combineLatest([auth.sessionPermissions$, route.paramMap]).pipe(takeUntilDestroyed(destroy)).subscribe(([session, params]) => {
      if (session?.revision !== this.sessionRevision) {
        this.resetForSession(session);
        if (this.allowed) this.load();
      }
      const raw = params.get('caseId');
      if (raw) {
        if (!/^[1-9]\d*$/.test(raw) || !Number.isSafeInteger(Number(raw))) {
          this.message = 'El identificador del caso no es válido.';
          this.detailVisible = false;
          return;
        }
        if (this.allowed) this.loadDetail(Number(raw));
      } else {
        this.detailVisible = false;
        this.detailLoading = false;
        this.detail = undefined;
        this.closeVisible = false;
      }
    });
    destroy.onDestroy(() => { this.cancelled.next(); this.cancelled.complete(); });
  }

  get filtersActive(): boolean {
    const value = this.filterForm.getRawValue();
    return !!value.query.trim() || !!value.state || value.analystId !== null || !!value.from || !!value.to;
  }

  caseFilters(): AdministrativeCaseFilters {
    const value = this.filterForm.getRawValue();
    return {
      query: value.query.trim() || null,
      state: value.state,
      analystId: this.canAssign && value.analystId ? value.analystId : null,
      from: value.from || null,
      to: value.to || null,
    };
  }

  applyFilters(): void {
    if (!this.allowed || this.busy || this.pending) return;
    this.page = 0;
    this.load();
  }

  clearFilters(): void {
    if (this.busy || this.pending) return;
    this.filterForm.reset({ query: '', state: null, analystId: null, from: '', to: '' }, { emitEvent: false });
    this.page = 0;
    this.load();
  }

  onPageChange(event: { page?: number; rows?: number }): void {
    if (this.busy || this.pending) return;
    if (event.rows && this.pageSizes.includes(event.rows)) this.size = event.rows;
    this.page = event.page ?? 0;
    this.load();
  }

  load(): void {
    if (!this.allowed || this.busy || this.pending) return;
    this.busy = true; this.message = ''; this.analyst.disable({ emitEvent: false });
    forkJoin({
      cases: this.api.list(this.page, this.size, this.caseFilters()),
      analysts: this.canAssign ? this.api.analysts() : of([] as CaseAnalyst[]),
    }).pipe(takeUntil(this.cancelled)).subscribe({
      next: result => {
        this.cases = result.cases; this.analysts = result.analysts;
        this.analystFilterOptions = [{ personId: null, name: 'Todos los analistas' }, ...result.analysts];
        this.busy = false; this.analyst.reset(null); this.updateSelector();
        if (this.caseId && !this.detailLoading) {
          if (this.detail) {
            this.reloadActiveCase();
          } else {
            this.loadDetail(this.caseId);
          }
        }
      },
      error: error => this.failure(error, this.director ? VIEW_EXTERNAL_CASES : VIEW_ASSIGNED_EXTERNAL_CASES),
    });
  }

  open(caseId?: number, trigger?: HTMLButtonElement): void {
    if (this.busy || this.pending) return;
    if (trigger) this.detailTrigger = trigger;
    void this.router.navigate(caseId ? ['/certificados/casos', caseId] : ['/certificados/casos']);
  }

  closeCaseDetail(): void {
    if (this.busy || this.pending) return;
    if (this.caseId !== undefined) {
      void this.router.navigate(['/certificados/casos']);
    } else {
      this.detailVisible = false;
    }
  }

  restoreCaseFocus(): void {
    if (this.detailTrigger?.isConnected) {
      this.detailTrigger.focus();
    }
    this.detailTrigger = undefined;
  }

  refreshDetail(): void {
    if (this.busy || this.pending) return;
    // load() refresca la bandeja y, al existir detalle activo, recarga el caso una sola vez.
    this.load();
  }

  assign(): void {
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

  start(): void {
    if (!this.allowed || !this.canStart || !this.detail || this.busy) return;
    if ((this.pending && this.pending.kind !== 'start') || (!this.pending && this.detail.caseInfo.state !== 'ASIGNADO')) return;
    this.pending = { kind: 'start' }; this.busy = true; this.message = '';
    this.api.start(this.detail.caseInfo.caseId).pipe(takeUntil(this.cancelled)).subscribe({
      next: result => this.confirm(result, 'Atención iniciada correctamente.'),
      error: error => this.failure(error, START_ASSIGNED_EXTERNAL_CASE),
    });
  }

  get closeReady(): boolean {
    return this.canClose && this.detail?.caseInfo.state === 'EN_REVISION' && !!this.detail.requests.length
      && this.detail.requests.every(request => ['EMITIDA', 'DENEGADA', 'CERRADA_SIN_EMISION'].includes(request.state));
  }

  requestClose(): void {
    if (!this.closeReady || this.busy || this.closeClosing || this.closeVisible) return;
    this.closeVisible = true;
  }

  cancelClose(): void {
    if (this.busy || this.pending || !this.closeVisible) return;
    this.closeVisible = false; this.closeClosing = true;
  }

  close(): void {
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

  private loadDetail(caseId: number): void {
    if (!this.allowed) return;
    if (this.detailVisible && this.caseId === caseId && this.detail) return;
    this.caseId = caseId;
    this.detailVisible = true;
    this.detailLoading = true;
    this.detail = undefined;
    this.closeVisible = false;
    this.message = '';
    this.api.detail(caseId).pipe(takeUntil(this.cancelled)).subscribe({
      next: detail => { this.detail = detail; this.detailLoading = false; this.updateSelector(); },
      error: error => {
        this.detailLoading = false;
        this.failure(error, this.director ? VIEW_EXTERNAL_CASES : VIEW_ASSIGNED_EXTERNAL_CASES);
        if (error.status === 404) this.closeCaseDetail();
      },
    });
  }

  private reloadActiveCase(): void {
    if (!this.caseId || !this.allowed) return;
    this.api.detail(this.caseId).pipe(takeUntil(this.cancelled)).subscribe({
      next: detail => { this.detail = detail; this.updateSelector(); },
      error: error => this.failure(error, this.director ? VIEW_EXTERNAL_CASES : VIEW_ASSIGNED_EXTERNAL_CASES),
    });
  }

  private confirm(detail: AdministrativeCaseDetail, message: string): void {
    this.detail = detail; this.pending = undefined; this.busy = false; this.message = message;
    if (this.cases) this.cases = { ...this.cases,
      content: this.cases.content.map(item => item.caseId === detail.caseInfo.caseId ? detail.caseInfo : item) };
    this.updateSelector();
  }

  private updateSelector(): void {
    if (this.canAssign && this.detail?.caseInfo.state === 'RECIBIDO' && !this.pending) this.analyst.enable({ emitEvent: false });
    else this.analyst.disable({ emitEvent: false });
  }

  private resetForSession(session: SessionPermissions | null): void {
    this.cancelled.next();
    this.clear();
    this.sessionRevision = session?.revision;
    this.revision = session?.revision;
    const permissions = this.auth.isLocalMode() ? session?.permissions ?? [] : [];
    this.director = permissions.includes(VIEW_EXTERNAL_CASES);
    this.allowed = this.director || permissions.includes(VIEW_ASSIGNED_EXTERNAL_CASES);
    this.canAssign = this.director && permissions.includes(ASSIGN_EXTERNAL_CASE);
    this.canStart = !this.director && permissions.includes(START_ASSIGNED_EXTERNAL_CASE);
    this.canReview = this.demonstration && !this.director && permissions.includes(REVIEW_ASSIGNED_EXTERNAL_REQUEST);
    this.canDownload = this.demonstration && !this.director && permissions.includes(DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE);
    this.canClarify = this.demonstration && !this.director && permissions.includes(REGISTER_EXTERNAL_CLARIFICATION);
    this.canClose = this.demonstration && !this.director && permissions.includes(CLOSE_ASSIGNED_EXTERNAL_CASE);
  }

  private clear(): void {
    this.closeVisible = false;
    this.closeClosing = false;
    this.detailVisible = false;
    this.detailLoading = false;
    this.busy = false; this.pending = undefined; this.detail = undefined; this.cases = undefined;
    this.analysts = []; this.message = ''; this.analyst.reset(null); this.analyst.disable({ emitEvent: false });
    this.analystFilterOptions = [{ personId: null, name: 'Todos los analistas' }];
    this.caseId = undefined; this.detailTrigger = undefined; this.page = 0; this.size = 20;
    this.filterForm.reset({ query: '', state: null, analystId: null, from: '', to: '' }, { emitEvent: false });
  }

  private failure(error: { status?: number; error?: { message?: string } }, permission: string): void {
    this.busy = false;
    this.detailLoading = false;
    if (error.status === 401 || error.status === 403) {
      const revision = this.revision; this.clear(); this.allowed = false;
      if (revision !== undefined) {
        if (error.status === 401) this.auth.expireLocalSession(revision);
        else this.auth.revokeLocalPermission(revision, permission);
      }
      this.message = 'Tu sesión o permiso ya no permite esta operación.';
    } else if (error.status && error.status >= 400 && error.status < 500) {
      this.pending = undefined;
      if (error.status === 404) {
        this.detail = undefined;
        this.detailVisible = false;
        this.caseId = undefined;
      }
      this.message = error.error?.message || 'No se encontró un caso disponible para este usuario.';
      this.updateSelector();
    } else {
      this.message = this.pending
        ? 'No se pudo confirmar la operación. Reintenta la misma acción; las fechas confirmadas no cambiarán.'
        : 'No se pudo cargar la bandeja. Inténtalo de nuevo.';
    }
  }
}
