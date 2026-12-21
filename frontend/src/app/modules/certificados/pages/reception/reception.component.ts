import { Component, DestroyRef, Inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { REGISTER_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { ReceptionApplicant, ReceptionCreate, ReceptionDetail } from '../../interfaces/reception.interface';
import { ReceptionService } from '../../services/reception.service';

@Component({
  selector: 'app-reception',
  templateUrl: './reception.component.html',
  styleUrls: ['./reception.component.scss'],
})
export class ReceptionComponent {
  allowed = false;
  busy = false;
  message = '';
  applicant?: ReceptionApplicant;
  result?: ReceptionDetail;
  selected: number[] = [];
  confirmVisible = false;
  confirmClosing = false;
  readonly identification = this.fb.nonNullable.control('SYNTHETIC-EXT-1', [Validators.required, Validators.maxLength(20)]);
  readonly form = this.fb.nonNullable.group({
    sender: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    subject: ['', [Validators.required, Validators.maxLength(255)]],
    summary: ['', [Validators.required, Validators.maxLength(1000)]],
    receivedAt: ['', Validators.required],
  });
  private key?: string;
  private pending?: ReceptionCreate;
  private revision?: number;
  private readonly cancelled = new Subject<void>();

  constructor(private readonly fb: FormBuilder, private readonly api: ReceptionService,
              private readonly auth: AuthService, destroy: DestroyRef,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly demonstration: boolean) {
    this.auth.sessionPermissions$.pipe(takeUntilDestroyed(destroy)).subscribe(session => {
      const allowed = auth.isMockMode() && !!session?.permissions.includes(REGISTER_EXTERNAL_CASE);
      if (session?.revision !== this.revision || !allowed) {
        this.cancelled.next();
        this.clear();
      }
      this.revision = session?.revision;
      this.allowed = allowed;
    });
    destroy.onDestroy(() => { this.cancelled.next(); this.cancelled.complete(); });
    this.identification.valueChanges.pipe(takeUntilDestroyed(destroy)).subscribe(() => {
      this.applicant = undefined;
      this.selected = [];
    });
  }
  get retrying() { return !!this.pending; }
  reviewRegistration() {
    if (!this.allowed || this.busy || this.result || this.confirmClosing || this.confirmVisible) return;
    this.form.markAllAsTouched();
    if (!this.pending && (this.form.invalid || !this.applicant || !this.selected.length)) {
      this.message = 'Completa el correo, consulta al solicitante y selecciona sus participaciones.'; return;
    }
    this.confirmVisible = true;
  }
  closeConfirmation() {
    if (this.busy || this.pending || !this.confirmVisible) return;
    this.confirmVisible = false; this.confirmClosing = true;
  }
  search() {
    if (!this.allowed || this.busy || this.pending || this.identification.invalid) return;
    this.busy = true; this.message = ''; this.applicant = undefined; this.selected = [];
    this.api.applicant(this.identification.value.trim()).pipe(takeUntil(this.cancelled)).subscribe({
      next: applicant => { this.applicant = applicant; this.busy = false; },
      error: error => this.failure(error),
    });
  }
  select(id: number, checked: boolean) {
    if (this.busy || this.pending || this.result) return;
    this.selected = checked ? [...new Set([...this.selected, id])] : this.selected.filter(value => value !== id);
  }
  submit() {
    if (!this.allowed || this.busy || this.result) return;
    if (!this.pending) {
      this.form.markAllAsTouched();
      if (this.form.invalid || !this.applicant || !this.selected.length) {
        this.message = 'Completa los datos del correo, consulta al solicitante y selecciona sus participaciones.';
        return;
      }
      const value = this.form.getRawValue();
      if (!value.sender.trim() || !value.subject.trim() || !value.summary.trim() || !Number.isFinite(Date.parse(value.receivedAt))) {
        this.message = 'Revisa los textos y la fecha de recepción.'; return;
      }
      this.pending = { ...value, sender: value.sender.trim(), subject: value.subject.trim(), summary: value.summary.trim(),
        receivedAt: new Date(value.receivedAt).toISOString(), personId: this.applicant.personId,
        participationIds: [...this.selected] };
      this.key = crypto.randomUUID();
      this.form.disable(); this.identification.disable();
    }
    this.busy = true; this.message = '';
    this.api.register(this.pending, this.key!).pipe(takeUntil(this.cancelled)).subscribe({
      next: detail => { this.result = detail; this.pending = undefined; this.busy = false; },
      error: error => this.failure(error),
    });
  }
  refresh() {
    if (!this.allowed || this.busy || !this.result || !this.key) return;
    this.busy = true; this.message = '';
    this.api.detail(this.result.caseId, this.key).pipe(takeUntil(this.cancelled)).subscribe({
      next: detail => { this.result = detail; this.busy = false; },
      error: error => this.failure(error),
    });
  }
  newRegistration() { if (!this.busy && !this.pending) this.clear(); }
  private clear() {
    this.confirmVisible = false;
    this.busy = false; this.pending = undefined; this.key = undefined; this.result = undefined;
    this.applicant = undefined; this.selected = []; this.message = '';
    this.form.reset(); this.form.enable(); this.identification.enable({ emitEvent: false });
  }
  private failure(error: { status?: number; error?: { message?: string } }) {
    this.busy = false;
    if (error.status === 401 || error.status === 403) {
      const revision = this.revision;
      this.clear(); this.allowed = false;
      if (revision !== undefined) {
        if (error.status === 401) this.auth.expireMockSession(revision);
        else this.auth.revokeMockPermission(revision, REGISTER_EXTERNAL_CASE);
      }
      this.message = 'Tu sesión o permiso de recepción ya no está disponible. Vuelve a iniciar sesión.';
    } else if (error.status && error.status >= 400 && error.status < 500) {
      if (this.pending) {
        this.pending = undefined; this.key = undefined; this.form.enable(); this.identification.enable({ emitEvent: false });
      }
      this.message = error.error?.message || 'Revisa los datos del registro y actualiza las participaciones.';
    } else {
      this.message = this.pending
        ? 'No se pudo confirmar el registro. Reintenta sin cambiar los datos: no se duplicará el caso.'
        : 'No se pudo completar la consulta. Inténtalo de nuevo.';
    }
  }
}
