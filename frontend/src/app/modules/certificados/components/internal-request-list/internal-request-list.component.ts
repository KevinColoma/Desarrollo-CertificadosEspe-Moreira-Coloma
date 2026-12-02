/**
 * Archivo: internal-request-list.component.ts. Modulo: certificados.
 * Consulta la bandeja paginada de solicitudes propias de la sesion vigente.
 */
import { ChangeDetectionStrategy, Component, Input, signal } from '@angular/core';
import { Observable, Subject, catchError, filter, map, merge, of, startWith, switchMap } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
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
  readonly labels = REQUEST_STATUS_LABELS;
  readonly formatDate = formatLocalDate;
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
    this.pages.next(page);
  }

  private load(page: number): Observable<ListState> {
    return this.requests.list(page, 20).pipe(
      map((result): ListState => ({ kind: 'ready', result })),
      catchError((error: unknown): Observable<ListState> => {
        if (httpStatus(error) === 401) {
          this.auth.expireMockSession(this.revision);
          return of({ kind: 'blocked' });
        }
        return of({ kind: 'error', message: requestQueryError(error), page });
      }),
      startWith<ListState>({ kind: 'loading' }),
    );
  }
}
