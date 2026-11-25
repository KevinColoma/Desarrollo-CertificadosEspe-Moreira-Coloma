/**
 * Archivo: auth.types.ts.
 * Modulo: certificados.
 * Que hace: autenticacion y sesion.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
export type UserRole = 'ADMIN' | 'INTERNAL_REQUESTER' | 'EXTERNAL_REQUESTER';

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

export const MOCK_ROLES: { label: string; value: UserRole }[] = [
  { label: 'Administrador', value: 'ADMIN' },
  { label: 'Solicitante interno', value: 'INTERNAL_REQUESTER' },
  { label: 'Solicitante externo', value: 'EXTERNAL_REQUESTER' },
];
