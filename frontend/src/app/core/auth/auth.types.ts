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

export interface SessionPermissions {
  readonly revision: number;
  readonly permissions: readonly string[];
}
