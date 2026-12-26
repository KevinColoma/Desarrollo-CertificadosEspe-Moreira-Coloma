/**
 * Archivo: internal-request-list.component.ts. Modulo: certificados.
 * Consulta la bandeja paginada de solicitudes propias de la sesion vigente.
 */
import { ChangeDetectionStrategy, Component, Input, signal } from '@angular/core';
import { Observable, Subject, catchError, filter, map, merge, of, startWith, switchMap } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { InternalRequestPageResponseDTO } from '../../interfaces/internal-request-api.interface';
import { REQUEST_STATUS_LABELS, requestQueryError } from '../../models/internal-request-display';
import { httpStatus } from '../../models/participation-error';
import { formatLocalDate } from '../../models/participation-display';
import { InternalRequestService } from '../../services/internal-request.service';

type ListState =
  | { kind: 'loading' | 'blocked' }
  | { kind: 'ready'; result: InternalRequestPageResponseDTO }
  | { kind: 'error'; message: string; page: number };

@Component({
  selector: 'app-internal-request-list',
  templateUrl: './internal-request-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InternalRequestListComponent {
  @Input({ required: true }) revision!: number;

  readonly open = signal(false);
  readonly issuedOnly = signal(false);
  readonly detailClosing = signal(false);
  readonly labels = REQUEST_STATUS_LABELS;
  readonly formatDate = formatLocalDate;
  selectedId: number | null = null;
  private detailTrigger?: HTMLButtonElement;
  private readonly pages = new Subject<number>();
  readonly state$ = merge(this.pages, this.requests.registered$.pipe(
    filter(revision => revision === this.revision),
    map(() => 0),
  )).pipe(
    startWith(0),
    switchMap(page => this.load(page)),
  );

  constructor(private readonly requests: InternalRequestService, private readonly auth: AuthService) {}

  showPage(page: number): void {
    this.closeDetail();
    this.pages.next(page);
  }

  toggle(): void {
    this.closeDetail();
    this.open.set(!this.open());
  }

  toggleIssued(): void {
    this.closeDetail();
    this.issuedOnly.set(!this.issuedOnly());
    this.open.set(true);
    this.pages.next(0);
  }

  openDetail(id: number, trigger: HTMLButtonElement): void {
    if (this.detailClosing()) {
      return;
    }
    this.detailTrigger = trigger;
    this.selectedId = id;
  }

  closeDetail(): void {
    if (this.selectedId !== null) {
      // PrimeNG limpia el overlay en onHide. No reabrir mientras termina ese cierre.
      this.detailClosing.set(true);
      this.selectedId = null;
    }
  }

  restoreFocus(): void {
    this.detailClosing.set(false);
    if (this.detailTrigger?.isConnected) {
      // onHide precede al siguiente render; habilitar el origen antes de enfocarlo.
      this.detailTrigger.disabled = false;
      this.detailTrigger.focus();
    }
    this.detailTrigger = undefined;
  }

  private load(page: number): Observable<ListState> {
    return this.requests.list(page, 20, undefined, this.issuedOnly()).pipe(
      map((result): ListState => ({ kind: 'ready', result })),
      catchError((error: unknown): Observable<ListState> => {
        if (httpStatus(error) === 401) {
          this.closeDetail();
          this.auth.expireLocalSession(this.revision);
          return of({ kind: 'blocked' });
        }
        if (httpStatus(error) === 403) {
          this.closeDetail();
          this.auth.revokeLocalPermission(this.revision, VIEW_OWN_INTERNAL_REQUESTS);
          return of({ kind: 'blocked' });
        }
        return of({ kind: 'error', message: requestQueryError(error), page });
      }),
      startWith<ListState>({ kind: 'loading' }),
    );
  }
}
