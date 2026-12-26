import { Component, DestroyRef, Inject } from '@angular/core';
import { AbstractControl, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { REGISTER_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { ReceptionApplicant, ReceptionCreate, ReceptionDetail } from '../../interfaces/reception.interface';
import { ReceptionService } from '../../services/reception.service';

const nonBlank = (control: AbstractControl): ValidationErrors | null =>
  typeof control.value === 'string' && control.value.trim().length > 0 ? null : { blank: true };
const demoEmail = (control: AbstractControl): ValidationErrors | null => {
  if (typeof control.value !== 'string' || !control.value) return null;
  return /@[^\s@]+\.test$/i.test(control.value.trim()) ? null : { demoEmail: true };
};
const notFuture = (control: AbstractControl): ValidationErrors | null => {
  if (!control.value) return null;
  const time = Date.parse(control.value);
  if (!Number.isFinite(time)) return { invalidDate: true };
  return time > Date.now() ? { future: true } : null;
};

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
  readonly maxReceivedAt = this.localDateTimeValue(new Date());
  readonly identification = this.fb.nonNullable.control('SYNTHETIC-EXT-1', [Validators.required, Validators.maxLength(20)]);
  readonly form = this.fb.nonNullable.group({
    sender: ['', [Validators.required, nonBlank, Validators.email, demoEmail, Validators.maxLength(254)]],
    subject: ['', [Validators.required, nonBlank, Validators.maxLength(255)]],
    summary: ['', [Validators.required, nonBlank, Validators.maxLength(1000)]],
    receivedAt: ['', [Validators.required, notFuture]],
  });
  private key?: string;
  private pending?: ReceptionCreate;
  private revision?: number;
  private readonly cancelled = new Subject<void>();

  constructor(private readonly fb: FormBuilder, private readonly api: ReceptionService,
              private readonly auth: AuthService, destroy: DestroyRef,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly demonstration: boolean) {
    this.auth.sessionPermissions$.pipe(takeUntilDestroyed(destroy)).subscribe(session => {
      const allowed = auth.isLocalMode() && !!session?.permissions.includes(REGISTER_EXTERNAL_CASE);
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
  validationMessage(): string {
    if (this.form.controls.receivedAt.hasError('future')) {
      return 'La fecha de recepción no puede ser posterior a la fecha y hora actuales.';
    }
    if (this.form.controls.sender.hasError('demoEmail')) {
      return 'En la demostración usa un correo terminado en .test.';
    }
    if (this.form.controls.sender.hasError('email')) return 'Escribe un correo electrónico válido.';
    if (this.form.controls.sender.hasError('blank') || this.form.controls.subject.hasError('blank')
        || this.form.controls.summary.hasError('blank')) {
      return 'Completa todos los campos obligatorios sin dejar solo espacios.';
    }
    return 'Completa el correo, consulta al solicitante y selecciona sus participaciones.';
  }
  reviewRegistration() {
    if (!this.allowed || this.busy || this.result || this.confirmClosing || this.confirmVisible) return;
    this.form.markAllAsTouched();
    if (!this.pending && (this.form.invalid || !this.applicant || !this.selected.length)) {
      this.message = this.validationMessage(); return;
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
        this.message = this.validationMessage();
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
  private localDateTimeValue(date: Date): string {
    const pad = (value: number) => String(value).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
      + `T${pad(date.getHours())}:${pad(date.getMinutes())}`;
  }
  private failure(error: { status?: number; error?: { message?: string } }) {
    this.busy = false;
    if (error.status === 401 || error.status === 403) {
      const revision = this.revision;
      this.clear(); this.allowed = false;
      if (revision !== undefined) {
        if (error.status === 401) this.auth.expireLocalSession(revision);
        else this.auth.revokeLocalPermission(revision, REGISTER_EXTERNAL_CASE);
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
