import { Component, DestroyRef, EventEmitter, Input, OnChanges, Output } from '@angular/core';
import { AbstractControl, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { REGISTER_EXTERNAL_CLARIFICATION } from 'src/app/core/auth/auth.types';
import { ClarificationContext, ClarificationInput, ExternalClarification } from '../../interfaces/external-review.interface';
import { ClarificationService } from '../../services/clarification.service';
import { confirmDiscardChanges } from '../module-navigation/navigation-state';

const nonBlank = (control: AbstractControl): ValidationErrors | null =>
  typeof control.value === 'string' && control.value.trim().length > 0 ? null : { blank: true };

@Component({
  selector: 'app-external-clarification',
  templateUrl: './external-clarification.component.html',
  styleUrls: ['./external-clarification.component.scss'],
})
export class ExternalClarificationComponent implements OnChanges {
  @Input({ required: true }) caseId!: number;
  @Input({ required: true }) requestId!: number;
  @Input({ required: true }) participationId!: number;
  @Input({ required: true }) caseState!: string;
  @Input({ required: true }) requestState!: string;
  @Input() existing?: ExternalClarification | null;
  @Output() registered = new EventEmitter<void>();
  busy = false;
  expanded = false;
  closing = false;
  allowed = false;
  message = '';
  context?: ClarificationContext;
  pending?: ClarificationInput;
  private key?: string;
  private scope = '';
  private revision?: number;
  private readonly changed = new Subject<void>();
  readonly form = this.fb.nonNullable.group({
    reference: ['', [Validators.required, nonBlank, Validators.maxLength(120)]],
    summary: ['', [Validators.required, nonBlank, Validators.maxLength(700)]],
  });
  constructor(private readonly fb: FormBuilder, private readonly api: ClarificationService,
              private readonly auth: AuthService, destroy: DestroyRef) {
    auth.sessionPermissions$.pipe(takeUntilDestroyed(destroy)).subscribe(session => {
      this.changed.next(); this.clear(); this.revision = session?.revision;
      this.allowed = auth.isLocalMode() && !!session?.permissions.includes(REGISTER_EXTERNAL_CLARIFICATION);
    });
    destroy.onDestroy(() => { this.changed.next(); this.changed.complete(); });
  }
  get clarification() { return this.context?.clarification ?? this.existing; }
  get editable() {
    return this.allowed && this.caseState === 'EN_REVISION' && this.context?.state === 'OBSERVADA'
      && !!this.context.observedReviewId && !this.clarification;
  }
  ngOnChanges() {
    const scope = `${this.caseId}/${this.requestId}`;
    if (scope !== this.scope) { this.changed.next(); this.clear(); this.scope = scope; }
    if (this.caseState === 'CERRADO') {
      this.changed.next(); this.pending = undefined; this.key = undefined; this.busy = false; this.form.disable();
    }
  }
  open() {
    if (!this.allowed || this.busy || this.pending || this.closing) return;
    this.busy = true; this.expanded = true; this.message = '';
    this.api.context(this.caseId, this.requestId).pipe(takeUntil(this.changed)).subscribe({
      next: context => { this.context = context; this.busy = false; },
      error: error => this.failure(error),
    });
  }
  closeDialog() {
    if (this.busy || this.pending || !this.expanded) return;
    if (this.editable && this.form.dirty && !confirmDiscardChanges()) return;
    this.expanded = false; this.closing = true;
  }
  submit() {
    if (!this.allowed || this.busy || this.caseState !== 'EN_REVISION') return;
    if (!this.pending) {
      this.form.markAllAsTouched(); const value = this.form.getRawValue();
      if (!this.editable || this.form.invalid || !value.reference.trim() || !value.summary.trim()) {
        this.message = 'Completa la referencia y el resumen de la aclaración recibida.'; return;
      }
      this.pending = { observedReviewId: this.context!.observedReviewId!, reference: value.reference.trim(), summary: value.summary.trim() };
      this.key = crypto.randomUUID(); this.form.disable();
    }
    this.busy = true; this.message = '';
    this.api.register(this.caseId, this.requestId, this.pending, this.key!).pipe(takeUntil(this.changed)).subscribe({
      next: context => {
        this.context = context; this.pending = undefined; this.busy = false;
        this.message = 'Aclaración registrada. La solicitud vuelve a EN_REVISION.'; this.registered.emit();
      },
      error: error => this.failure(error),
    });
  }
  private clear() {
    this.busy = false; this.expanded = false; this.pending = undefined; this.key = undefined;
    this.context = undefined; this.message = ''; this.form.reset(); this.form.enable();
  }
  private failure(error: { status?: number; error?: { message?: string } }) {
    this.busy = false;
    if (error.status === 401 || error.status === 403) {
      const revision = this.revision; this.clear(); this.allowed = false;
      if (revision !== undefined) {
        if (error.status === 401) this.auth.expireLocalSession(revision);
        else this.auth.revokeLocalPermission(revision, REGISTER_EXTERNAL_CLARIFICATION);
      }
      this.message = 'Tu sesión o permiso ya no permite registrar aclaraciones.';
    } else if (error.status && error.status >= 400 && error.status < 500) {
      this.pending = undefined; this.key = undefined; this.form.enable();
      this.message = error.error?.message || 'No se puede registrar la aclaración. Actualiza el detalle.';
    } else this.message = this.pending
      ? 'No se pudo confirmar. Reintenta la misma aclaración sin cambiar los datos.'
      : 'No se pudo consultar la aclaración.';
  }
}
