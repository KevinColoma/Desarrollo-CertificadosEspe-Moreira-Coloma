/**
 * Archivo: participation-request.component.ts. Modulo: certificados.
 * Consulta el seguimiento de la participacion y confirma el alta cuando esta habilitada.
 */
import { ChangeDetectionStrategy, Component, DestroyRef, Inject, Input, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { CREATE_OWN_INTERNAL_REQUEST, SessionPermissions } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { InternalRequestResponseDTO } from '../../interfaces/internal-request-api.interface';
import { registrationError, REQUEST_STATUS_LABELS, requestQueryError } from '../../models/internal-request-display';
import { httpStatus } from '../../models/participation-error';
import { InternalRequestService } from '../../services/internal-request.service';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';

@Component({
  selector: 'app-participation-request',
  templateUrl: './participation-request.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ParticipationRequestComponent implements OnInit {
  @Input({ required: true }) participationId!: number;
  @Input({ required: true }) session!: SessionPermissions;

  readonly labels = REQUEST_STATUS_LABELS;
  readonly request = signal<InternalRequestResponseDTO | null>(null);
  readonly loading = signal(false);
  readonly queryError = signal('');
  readonly confirming = signal(false);
  readonly sending = signal(false);
  readonly error = signal('');
  readonly notice = signal('');

  constructor(private readonly requests: InternalRequestService, private readonly auth: AuthService,
              private readonly destroyRef: DestroyRef,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly syntheticEmission: boolean) {}

  get canRegister(): boolean {
    return this.auth.isLocalMode() && this.session.permissions.includes(CREATE_OWN_INTERNAL_REQUEST);
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    if (this.loading()) {
      return;
    }
    this.loading.set(true);
    this.queryError.set('');
    this.requests.list(0, 1, this.participationId).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false)),
    ).subscribe({
      next: page => this.request.set(page.items[0] ?? null),
      error: (error: unknown) => {
        if (httpStatus(error) === 401) {
          this.auth.expireLocalSession(this.session.revision);
        } else {
          this.queryError.set(requestQueryError(error));
        }
      },
    });
  }

  beginConfirmation(): void {
    if (this.canRegister && !this.loading() && !this.queryError() && !this.request() && !this.sending()) {
      this.error.set('');
      this.confirming.set(true);
    }
  }

  register(): void {
    if (!this.canRegister || !this.confirming() || this.sending()) {
      return;
    }
    this.confirming.set(false);
    this.sending.set(true);
    const { revision } = this.session;
    this.requests.register(this.participationId, revision).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.sending.set(false)),
    ).subscribe({
      next: ({ request, created }) => {
        this.request.set(request);
        if (!created) {
          this.notice.set('La solicitud ya estaba registrada.');
        } else if (request.status === 'EMITIDA') {
          this.notice.set('Solicitud registrada. Certificado emitido.');
        } else {
          this.notice.set('Solicitud registrada.');
        }
      },
      error: (error: unknown) => {
        if (httpStatus(error) === 401) {
          this.auth.expireLocalSession(revision);
        } else {
          this.error.set(registrationError(error));
        }
      },
    });
  }
}
