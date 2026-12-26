/**
 * Archivo: internal-request-detail.component.ts. Modulo: certificados.
 * Consulta una solicitud propia y los metadatos de su certificado existente.
 * Solo lectura; cancela resultados al cerrar, cambiar seleccion o perder sesion.
 */
import { ChangeDetectionStrategy, Component, EventEmitter, Inject, Input, Output } from '@angular/core';
import { BehaviorSubject, Observable, Subject, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';
import { VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { InternalRequestResponseDTO } from '../../interfaces/internal-request-api.interface';
import { REQUEST_STATUS_LABELS, requestQueryError } from '../../models/internal-request-display';
import { httpStatus } from '../../models/participation-error';
import { formatLocalDate } from '../../models/participation-display';
import { InternalRequestService } from '../../services/internal-request.service';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';

type DetailState =
  | { kind: 'closed' | 'loading' | 'blocked' }
  | { kind: 'ready'; request: InternalRequestResponseDTO }
  | { kind: 'error'; message: string; retryable: boolean };

@Component({
  selector: 'app-internal-request-detail',
  templateUrl: './internal-request-detail.component.html',
  styleUrls: ['./internal-request-detail.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InternalRequestDetailComponent {
  @Input({ required: true }) revision!: number;
  @Output() readonly closed = new EventEmitter<void>();
  @Output() readonly hidden = new EventEmitter<void>();
  readonly labels = REQUEST_STATUS_LABELS;
  readonly formatDate = formatLocalDate;
  readonly dialogStyle = { width: '40rem', maxWidth: '95vw' };
  private readonly selection = new BehaviorSubject<number | null>(null);
  private readonly attempts = new Subject<void>();

  @Input() set requestId(value: number | null) {
    this.selection.next(value);
  }

  get requestId(): number | null {
    return this.selection.value;
  }

  readonly state$: Observable<DetailState> = combineLatest([this.selection, this.auth.sessionPermissions$]).pipe(
    switchMap(([id, session]): Observable<DetailState> => {
      if (id === null) {
        return of({ kind: 'closed' });
      }
      if (!this.auth.isLocalMode() || session?.revision !== this.revision
          || !session.permissions.includes(VIEW_OWN_INTERNAL_REQUESTS)) {
        return of({ kind: 'blocked' });
      }
      return this.attempts.pipe(startWith(void 0), switchMap(() => this.load(id)));
    }),
  );

  constructor(private readonly requests: InternalRequestService, private readonly auth: AuthService,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly technicalPdf: boolean) {}

  retry(): void {
    this.attempts.next();
  }

  close(): void {
    if (this.requestId !== null) {
      this.selection.next(null);
      this.closed.emit();
    }
  }

  private load(id: number): Observable<DetailState> {
    return this.requests.detail(id).pipe(
      map((request): DetailState => {
        if (request.requestId !== id) {
          throw new Error('Unexpected request detail.');
        }
        return { kind: 'ready', request };
      }),
      catchError((error: unknown): Observable<DetailState> => {
        const status = httpStatus(error);
        if (status === 401) {
          this.auth.expireLocalSession(this.revision);
          return of({ kind: 'blocked' });
        }
        if (status === 403) {
          this.auth.revokeLocalPermission(this.revision, VIEW_OWN_INTERNAL_REQUESTS);
          return of({ kind: 'blocked' });
        }
        return of({ kind: 'error', message: status === 404 ? 'Solicitud no disponible.' : requestQueryError(error),
          retryable: status !== 404 });
      }),
      startWith<DetailState>({ kind: 'loading' }),
    );
  }
}
