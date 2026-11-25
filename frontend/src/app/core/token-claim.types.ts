/**
 * Archivo: token-claim.types.ts.
 * Modulo: certificados.
 * Que hace: claims del token de identidad.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
export interface TokenClaim {
  familyName: string;
  givenName: string;
  email: string;
  preferredUsername: string;
  name: string;
  username: string;
}
