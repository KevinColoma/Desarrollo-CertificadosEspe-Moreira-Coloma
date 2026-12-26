/**
 * Archivo: participation-detail.component.ts. Modulo: certificados.
 * Carga una participacion al abrir el dialogo y presenta la ficha de su categoria.
 */
import { ChangeDetectionStrategy, Component, EventEmitter, Inject, Input, Output } from '@angular/core';
import { BehaviorSubject, Observable, Subject, catchError, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';
import { SessionPermissions, VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { ParticipationDetailResponseDTO } from '../../interfaces/participation-api.interface';
import { CATEGORY_LABELS, STATUS_LABELS, formatLocalDate } from '../../models/participation-display';
import { AccessFailure, httpStatus, participationError } from '../../models/participation-error';
import { ParticipationService } from '../../services/participation.service';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';

interface DetailField {
  label: string;
  value: string | number | null;
}

type DetailState =
  | { kind: 'closed' | 'loading' | 'blocked' }
  | { kind: 'ready'; detail: ParticipationDetailResponseDTO; fields: DetailField[] | null }
  | { kind: 'error'; message: string; retryable: boolean };

@Component({
  selector: 'app-participation-detail',
  templateUrl: './participation-detail.component.html',
  styleUrls: ['./participation-detail.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ParticipationDetailComponent {
  @Input() session: SessionPermissions | null = null;
  @Output() readonly accessFailure = new EventEmitter<AccessFailure>();
  @Output() readonly closed = new EventEmitter<void>();
  @Output() readonly hidden = new EventEmitter<void>();

  readonly categoryLabels = CATEGORY_LABELS;
  readonly statusLabels = STATUS_LABELS;
  readonly formatDate = formatLocalDate;
  readonly dialogStyle = { width: '44rem', maxWidth: '95vw' };
  readonly requestViewPermission = VIEW_OWN_INTERNAL_REQUESTS;

  private readonly selection = new BehaviorSubject<number | null>(null);
  private readonly attempts = new Subject<void>();

  @Input() set participationId(id: number | null) {
    this.selection.next(id);
  }

  get participationId(): number | null {
    return this.selection.value;
  }

  readonly state$: Observable<DetailState> = this.selection.pipe(
    distinctUntilChanged(),
    switchMap(id => id === null ? of({ kind: 'closed' } as const) : this.attempts.pipe(
      startWith(void 0),
      switchMap(() => this.loadDetail(id)),
    )),
  );

  constructor(private readonly service: ParticipationService,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly demonstration: boolean) {}

  retry(): void {
    this.attempts.next();
  }

  close(): void {
    this.selection.next(null);
    this.closed.emit();
  }

  private loadDetail(id: number): Observable<DetailState> {
    return this.service.detail(id).pipe(
      map((detail): DetailState => ({ kind: 'ready', detail, fields: categoryFields(detail) })),
      catchError((error: unknown): Observable<DetailState> => {
        const status = httpStatus(error);
        if (status === 401 || status === 403) {
          this.accessFailure.emit(status);
          return of({ kind: 'blocked' });
        }
        return of({ kind: 'error', message: participationError(status, true), retryable: status !== 404 });
      }),
      startWith<DetailState>({ kind: 'loading' }),
    );
  }
}

// El discriminador proviene de la participacion; las fichas no incluyen un tipo propio.
function categoryFields(detail: ParticipationDetailResponseDTO): DetailField[] | null {
  switch (detail.category) {
    case 'PROYECTO': {
      const project = detail.directProject;
      return [
        { label: 'Código de proyecto', value: project.code },
        { label: 'Estado del proyecto', value: project.status },
        { label: 'Inicio del proyecto', value: formatLocalDate(project.startDate, true) },
        { label: 'Fin del proyecto', value: formatLocalDate(project.endDate, true) },
        { label: 'Fecha de liquidación', value: formatLocalDate(project.settlementDate, true) },
        { label: 'Observación del estado', value: project.statusObservation },
      ];
    }
    case 'LIBRO': {
      const book = detail.activity.categoryDetails;
      return book && [
        { label: 'ISBN', value: book.isbn },
        { label: 'Editorial', value: book.publisher },
        { label: 'Edición', value: book.edition },
        { label: 'Idioma', value: book.language },
        { label: 'Fecha de publicación', value: formatLocalDate(book.publicationDate, true) },
      ];
    }
    case 'PUBLICACION': {
      const publication = detail.activity.categoryDetails;
      return publication && [
        { label: 'DOI', value: publication.doi },
        { label: 'Revista', value: publication.journal },
        { label: 'Fecha de publicación', value: formatLocalDate(publication.publicationDate, true) },
        { label: 'SJR', value: publication.sjr },
        { label: 'Cuartil', value: publication.quartile },
        { label: 'Índice H', value: publication.hIndex },
        { label: 'ISSN', value: publication.issn },
      ];
    }
    case 'GRUPO': {
      const group = detail.activity.categoryDetails;
      return group && [
        { label: 'Código del grupo', value: group.code },
        { label: 'Estado institucional', value: group.institutionalStatus },
      ];
    }
    case 'RED': {
      const network = detail.activity.categoryDetails;
      return network && [
        { label: 'Alcance', value: network.scope },
        { label: 'Estado institucional', value: network.institutionalStatus },
      ];
    }
  }
}
