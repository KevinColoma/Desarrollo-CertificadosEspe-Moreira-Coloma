/**
 * Archivo: auth.types.ts.
 * Modulo: certificados.
 * Que hace: autenticacion y sesion.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
export interface UserProfile {
  username: string;
  nombres: string;
  correo: string;
  urlFoto: string;
  institutionalId?: string;
  identification?: string;
  personalEmail?: string;
  personType?: string;
  location?: string;
  degree?: string;
  escalafon?: string;
  nationality?: string;
  gender?: string;
}

export interface MeResponse {
  username: string;
  displayName: string;
  email: string;
  institutionalId?: string;
  identification?: string;
  personalEmail?: string;
  personType?: string;
  location?: string;
  degree?: string;
  escalafon?: string;
  nationality?: string;
  gender?: string;
  photoUrl?: string;
  roles: string[];
}

export interface MockMeResponse {
  username: string;
  displayName: string;
  roles: string[];
  permissions: string[];
}

export const VIEW_OWN_PARTICIPATIONS = 'VIEW_OWN_PARTICIPATIONS';
export const VIEW_OWN_INTERNAL_REQUESTS = 'VIEW_OWN_INTERNAL_REQUESTS';
export const CREATE_OWN_INTERNAL_REQUEST = 'CREATE_OWN_INTERNAL_REQUEST';
export const GENERATE_OWN_GROUPED_CERTIFICATE = 'GENERATE_OWN_GROUPED_CERTIFICATE';
export const REGISTER_EXTERNAL_CASE = 'REGISTER_EXTERNAL_CASE';
export const VIEW_EXTERNAL_CASES = 'VIEW_EXTERNAL_CASES';
export const VIEW_ASSIGNED_EXTERNAL_CASES = 'VIEW_ASSIGNED_EXTERNAL_CASES';
export const ASSIGN_EXTERNAL_CASE = 'ASSIGN_EXTERNAL_CASE';
export const START_ASSIGNED_EXTERNAL_CASE = 'START_ASSIGNED_EXTERNAL_CASE';
export const REVIEW_ASSIGNED_EXTERNAL_REQUEST = 'REVIEW_ASSIGNED_EXTERNAL_REQUEST';
export const DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE = 'DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE';
export const REGISTER_EXTERNAL_CLARIFICATION = 'REGISTER_EXTERNAL_CLARIFICATION';
export const CLOSE_ASSIGNED_EXTERNAL_CASE = 'CLOSE_ASSIGNED_EXTERNAL_CASE';
export const CONFIRM_EXTERNAL_SIGNATURE = 'CONFIRM_EXTERNAL_SIGNATURE';
export const VIEW_DIRECTOR_DASHBOARD = 'VIEW_DIRECTOR_DASHBOARD';

export interface SessionPermissions {
  readonly revision: number;
  readonly permissions: readonly string[];
}
