/**
 * Archivo: participation-api.interface.ts. Modulo: certificados.
 * Representa el contrato JSON de solo lectura del portafolio.
 */
export type ParticipationCategory = 'PROYECTO' | 'LIBRO' | 'PUBLICACION' | 'GRUPO' | 'RED';
export type ParticipationStatus = 'REGISTRADA' | 'COMPLETADA' | 'ABANDONADA' | 'ANULADA';
export type ParticipationSortField = 'startDate' | 'name' | 'participationId';
export type SortDirection = 'asc' | 'desc';

export interface ParticipationQuery {
  readonly category: ParticipationCategory | null;
  readonly participationStatus: ParticipationStatus | null;
  readonly page: number;
  readonly size: number;
  readonly sortField: ParticipationSortField;
  readonly direction: SortDirection;
  readonly query: string | null;
  readonly year: number | null;
}

interface ParticipationFields {
  participationId: number;
  name: string;
  participationStatus: ParticipationStatus;
  startDate: string | null;
  endDate: string | null;
}

export interface ParticipationSummaryResponseDTO extends ParticipationFields {
  category: ParticipationCategory;
  directProjectStatus: string | null;
  functions: string[];
}

export interface ParticipationPageResponseDTO {
  items: ParticipationSummaryResponseDTO[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

interface ParticipationDetailFields extends ParticipationFields {
  observation: string | null;
  functions: { name: string; description: string | null }[];
  relatedProjects: RelatedProjectDTO[];
}

export interface RelatedProjectDTO {
  projectId: number;
  code: string | null;
  name: string;
  status: string;
  linkObservation: string | null;
}

interface DirectProjectDTO {
  projectId: number;
  code: string | null;
  name: string;
  status: string;
  startDate: string | null;
  endDate: string | null;
  settlementDate: string | null;
  statusObservation: string | null;
}

interface ActivityDetails {
  LIBRO: {
    bookId: number;
    isbn: string | null;
    publisher: string | null;
    edition: string | null;
    language: string | null;
    publicationDate: string | null;
  };
  PUBLICACION: {
    publicationId: number;
    doi: string | null;
    journal: string | null;
    publicationDate: string | null;
    sjr: number | null;
    quartile: string | null;
    hIndex: number | null;
    issn: string | null;
  };
  GRUPO: {
    groupId: number;
    code: string | null;
    institutionalStatus: string | null;
  };
  RED: {
    networkId: number;
    scope: string | null;
    institutionalStatus: string | null;
  };
}

type ActivityParticipation = {
  [Category in keyof ActivityDetails]: ParticipationDetailFields & {
    category: Category;
    directProject: null;
    activity: {
      activityId: number;
      name: string;
      description: string | null;
      categoryDetails: ActivityDetails[Category] | null;
    };
  };
}[keyof ActivityDetails];

export type ParticipationDetailResponseDTO = ActivityParticipation | (ParticipationDetailFields & {
  category: 'PROYECTO';
  directProject: DirectProjectDTO;
  activity: null;
});
