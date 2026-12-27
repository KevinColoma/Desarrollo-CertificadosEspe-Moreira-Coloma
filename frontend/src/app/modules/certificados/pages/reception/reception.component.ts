import { Component, DestroyRef, Inject } from '@angular/core';
import { AbstractControl, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { REGISTER_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { ReceptionApplicant, ReceptionApplicantCandidate, ReceptionCreate, ReceptionDetail,
  ReceptionParticipation } from '../../interfaces/reception.interface';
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
  candidates: ReceptionApplicantCandidate[] = [];
  candidatesSearched = false;
  selectedCandidate?: ReceptionApplicantCandidate;
  result?: ReceptionDetail;
  selected: number[] = [];
  confirmVisible = false;
  confirmClosing = false;
  resultVisible = false;
  participationQuery = '';
  participationCategory: string | null = null;
  participationPage = 1;
  participationPageSize = 5;
  readonly participationPageSizes = [5, 10, 20];
  readonly maxReceivedAt = this.localDateTimeValue(new Date());
  readonly applicantQuery = this.fb.nonNullable.control('SYNTHETIC-EXT-1', [
    Validators.required, Validators.minLength(2), Validators.maxLength(100),
  ]);
  readonly form = this.fb.nonNullable.group({
    sender: ['', [Validators.required, nonBlank, Validators.email, demoEmail, Validators.maxLength(254)]],
    subject: ['', [Validators.required, nonBlank, Validators.maxLength(255)]],
    summary: ['', [Validators.required, nonBlank, Validators.maxLength(1000)]],
    receivedAt: ['', [Validators.required, notFuture]],
  });
  private key?: string;
  private pending?: ReceptionCreate;
  private revision?: number;
  private resultTrigger?: HTMLButtonElement;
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
    this.applicantQuery.valueChanges.pipe(takeUntilDestroyed(destroy)).subscribe(() => {
      this.applicant = undefined;
      this.selected = [];
      this.candidates = [];
      this.candidatesSearched = false;
      this.selectedCandidate = undefined;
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
    return 'Completa el correo, busca y selecciona al solicitante y elige sus participaciones.';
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
    if (!this.allowed || this.busy || this.pending || this.applicantQuery.invalid) return;
    // El buscador admite nombre, cédula, id de persona, id docente, correo o departamento.
    this.busy = true; this.message = ''; this.applicant = undefined; this.selected = [];
    this.selectedCandidate = undefined; this.candidates = []; this.candidatesSearched = false;
    this.resetParticipationView();
    this.api.searchApplicants(this.applicantQuery.value.trim()).pipe(takeUntil(this.cancelled)).subscribe({
      next: candidates => {
        this.candidates = candidates;
        this.candidatesSearched = true;
        this.busy = false;
        if (candidates.length === 1) {
          this.selectCandidate(candidates[0]);
        }
      },
      error: error => this.failure(error),
    });
  }
  selectCandidate(candidate: ReceptionApplicantCandidate) {
    if (!this.allowed || this.busy || this.pending || this.result) return;
    this.busy = true; this.message = ''; this.applicant = undefined; this.selected = [];
    this.api.applicant(candidate.identification).pipe(takeUntil(this.cancelled)).subscribe({
      next: applicant => {
        this.applicant = applicant;
        this.selectedCandidate = candidate;
        this.candidates = [];
        this.candidatesSearched = false;
        this.busy = false;
        this.resetParticipationView();
      },
      error: error => this.failure(error),
    });
  }
  clearApplicantSelection(): void {
    if (this.busy || this.pending || this.result) return;
    this.applicant = undefined;
    this.selected = [];
    this.selectedCandidate = undefined;
    this.candidates = [];
    this.candidatesSearched = false;
    this.resetParticipationView();
  }
  select(id: number, checked: boolean) {
    if (this.busy || this.pending || this.result) return;
    this.selected = checked ? [...new Set([...this.selected, id])] : this.selected.filter(value => value !== id);
  }
  get participationCategories(): string[] {
    return [...new Set((this.applicant?.participations ?? []).map(item => item.category))]
      .sort((a, b) => a.localeCompare(b));
  }
  get filteredParticipations(): ReceptionParticipation[] {
    const query = this.participationQuery.trim().toLowerCase();
    return (this.applicant?.participations ?? []).filter(item =>
      (!this.participationCategory || item.category === this.participationCategory)
      && (!query || item.title.toLowerCase().includes(query) || item.category.toLowerCase().includes(query)
        || String(item.participationId).includes(query)));
  }
  get pagedParticipations(): ReceptionParticipation[] {
    const start = (this.participationPage - 1) * this.participationPageSize;
    return this.filteredParticipations.slice(start, start + this.participationPageSize);
  }
  get participationPageCount(): number {
    return Math.max(1, Math.ceil(this.filteredParticipations.length / this.participationPageSize));
  }
  get participationFiltersActive(): boolean {
    return !!this.participationQuery.trim() || this.participationCategory !== null;
  }
  get allFilteredSelected(): boolean {
    const filtered = this.filteredParticipations;
    return filtered.length > 0 && filtered.every(item => this.selected.includes(item.participationId));
  }
  onParticipationQuery(event: Event): void {
    this.participationQuery = (event.target as HTMLInputElement).value;
    this.participationPage = 1;
  }
  onParticipationCategory(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    this.participationCategory = value || null;
    this.participationPage = 1;
  }
  onParticipationPageSize(event: Event): void {
    const size = Number((event.target as HTMLSelectElement).value);
    if (this.participationPageSizes.includes(size)) this.participationPageSize = size;
    this.participationPage = 1;
  }
  clearParticipationFilters(): void {
    this.participationQuery = '';
    this.participationCategory = null;
    this.participationPage = 1;
  }
  participationPageChange(delta: number): void {
    const next = this.participationPage + delta;
    if (next < 1 || next > this.participationPageCount) return;
    this.participationPage = next;
  }
  selectFiltered(checked: boolean): void {
    if (this.busy || this.pending || this.result) return;
    const ids = this.filteredParticipations.map(item => item.participationId);
    this.selected = checked
      ? [...new Set([...this.selected, ...ids])]
      : this.selected.filter(id => !ids.includes(id));
  }
  private resetParticipationView(): void {
    this.participationQuery = '';
    this.participationCategory = null;
    this.participationPage = 1;
    this.participationPageSize = 5;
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
      this.form.disable(); this.applicantQuery.disable();
    }
    this.busy = true; this.message = '';
    this.api.register(this.pending, this.key!).pipe(takeUntil(this.cancelled)).subscribe({
      next: detail => {
        this.result = detail; this.pending = undefined; this.busy = false;
        this.resultVisible = true; this.confirmVisible = false; this.confirmClosing = true;
      },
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
  openResult(trigger?: HTMLButtonElement) {
    if (this.result && !this.busy && !this.pending) {
      this.resultTrigger = trigger;
      this.resultVisible = true;
    }
  }
  closeResult() {
    if (this.busy || this.pending) return;
    this.resultVisible = false;
  }
  restoreResultFocus(): void {
    if (this.resultTrigger?.isConnected) this.resultTrigger.focus();
    this.resultTrigger = undefined;
  }
  newRegistration() {
    if (!this.busy && !this.pending) {
      this.resultVisible = false;
      this.clear();
    }
  }
  private clear() {
    this.confirmVisible = false;
    this.resultVisible = false;
    this.busy = false; this.pending = undefined; this.key = undefined; this.result = undefined;
    this.applicant = undefined; this.selected = []; this.message = '';
    this.candidates = []; this.candidatesSearched = false; this.selectedCandidate = undefined;
    this.resultTrigger = undefined;
    this.resetParticipationView();
    this.form.reset(); this.form.enable();
    this.applicantQuery.reset('SYNTHETIC-EXT-1', { emitEvent: false });
    this.applicantQuery.enable({ emitEvent: false });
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
        this.pending = undefined; this.key = undefined; this.form.enable();
        this.applicantQuery.enable({ emitEvent: false });
      }
      this.message = error.error?.message || 'Revisa los datos del registro y actualiza las participaciones.';
    } else {
      this.message = this.pending
        ? 'No se pudo confirmar el registro. Reintenta sin cambiar los datos: no se duplicará el caso.'
        : 'No se pudo completar la consulta. Inténtalo de nuevo.';
    }
  }
}
