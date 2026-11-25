/**
 * Archivo: certificate-api.interface.ts.
 * Modulo: certificados.
 * Que hace: CRUD de certificados.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { CertificateStatus } from '../models/certificate-status.model';

export interface CertificateDTO {
  id: number;
  code: string;
  name: string;
  description?: string;
  status: CertificateStatus;
  createdAt?: string;
  updatedAt?: string;
}

export interface CertificateRequestDTO {
  code: string;
  name: string;
  description?: string;
  status: CertificateStatus;
}
