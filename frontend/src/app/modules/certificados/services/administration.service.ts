/**
 * Archivo: administration.service.ts. Modulo: certificados.
 * Cliente HTTP del panel de administracion; las mutaciones usan el CSRF de la sesion local.
 */
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import {
  AdminNotificationsOverview, AdminPermission, AdminRole, AdminUser, AuditPage, AvailablePerson,
  BackupView, Catalog, CatalogImportResult, CatalogItem, CreateUserRequest, ResetPasswordResult,
  SignerCreateRequest, SignerPerson, SignerSummary, SignerUpdateRequest, SystemOverview, SystemParameter,
  TemplateDetail, TemplateSummary,
} from '../interfaces/administration.interface';

@Injectable({ providedIn: 'root' })
export class AdministrationService {

  constructor(private readonly session: LocalSessionClient) {}

  overview(): Observable<SystemOverview> {
    return this.session.get('/private/admin/overview');
  }

  users(): Observable<AdminUser[]> {
    return this.session.get('/private/admin/users');
  }

  availablePersons(query: string): Observable<AvailablePerson[]> {
    return this.session.get('/private/admin/users/available-persons', { q: query ?? '' });
  }

  createUser(request: CreateUserRequest): Observable<AdminUser> {
    return this.session.send('POST', '/private/admin/users', request);
  }

  updateUserRoles(id: number, roleIds: number[]): Observable<AdminUser> {
    return this.session.send('PUT', `/private/admin/users/${id}/roles`, { roleIds });
  }

  updateUserStatus(id: number, status: string): Observable<AdminUser> {
    return this.session.send('PUT', `/private/admin/users/${id}/status`, { status });
  }

  resetPassword(id: number, newPassword?: string): Observable<ResetPasswordResult> {
    return this.session.send('POST', `/private/admin/users/${id}/reset-password`,
      newPassword ? { newPassword } : {});
  }

  roles(): Observable<AdminRole[]> {
    return this.session.get('/private/admin/roles');
  }

  createRole(name: string, description: string): Observable<AdminRole> {
    return this.session.send('POST', '/private/admin/roles', { name, description });
  }

  deleteRole(id: number): Observable<void> {
    return this.session.send('DELETE', `/private/admin/roles/${id}`, {});
  }

  permissions(): Observable<AdminPermission[]> {
    return this.session.get('/private/admin/permissions');
  }

  updateRolePermissions(id: number, permissionIds: number[]): Observable<AdminRole> {
    return this.session.send('PUT', `/private/admin/roles/${id}/permissions`, { permissionIds });
  }

  parameters(): Observable<SystemParameter[]> {
    return this.session.get('/private/admin/parameters');
  }

  updateParameter(key: string, value: string): Observable<SystemParameter> {
    return this.session.send('PUT', `/private/admin/parameters/${encodeURIComponent(key)}`, { value });
  }

  signers(): Observable<SignerSummary[]> {
    return this.session.get('/private/admin/signers');
  }

  signerPersons(query: string): Observable<SignerPerson[]> {
    return this.session.get('/private/admin/signers/persons', { q: query ?? '' });
  }

  createSigner(request: SignerCreateRequest): Observable<SignerSummary> {
    return this.session.send('POST', '/private/admin/signers', request);
  }

  updateSigner(id: number, request: SignerUpdateRequest): Observable<SignerSummary> {
    return this.session.send('PUT', `/private/admin/signers/${id}`, request);
  }

  deactivateSigner(id: number): Observable<SignerSummary> {
    return this.session.send('POST', `/private/admin/signers/${id}/deactivate`, {});
  }

  templates(): Observable<TemplateSummary[]> {
    return this.session.get('/private/admin/templates');
  }

  template(id: number): Observable<TemplateDetail> {
    return this.session.get(`/private/admin/templates/${id}`);
  }

  updateTemplate(id: number, version: string, content: string): Observable<TemplateDetail> {
    return this.session.send('PUT', `/private/admin/templates/${id}`, { version, content });
  }

  catalogs(): Observable<Catalog[]> {
    return this.session.get('/private/admin/catalogs');
  }

  upsertCatalogItem(catalogCode: string, item: Partial<CatalogItem>): Observable<Catalog> {
    return this.session.send('POST', `/private/admin/catalogs/${encodeURIComponent(catalogCode)}/items`, item);
  }

  updateCatalogItem(catalogCode: string, itemId: number, item: Partial<CatalogItem>): Observable<Catalog> {
    return this.session.send('PUT', `/private/admin/catalogs/${encodeURIComponent(catalogCode)}/items/${itemId}`, item);
  }

  importCatalogCsv(catalogCode: string, csv: string): Observable<CatalogImportResult> {
    return this.session.send('POST', `/private/admin/catalogs/${encodeURIComponent(catalogCode)}/import`, { csv });
  }

  notifications(): Observable<AdminNotificationsOverview> {
    return this.session.get('/private/admin/notifications');
  }

  audit(page: number, size: number, action = '', username = '', from = '', to = ''): Observable<AuditPage> {
    const params: Record<string, string | number> = { page, size };
    if (action.trim()) {
      params['action'] = action.trim();
    }
    if (username.trim()) {
      params['username'] = username.trim();
    }
    if (from.trim()) {
      params['from'] = from.trim();
    }
    if (to.trim()) {
      params['to'] = to.trim();
    }
    return this.session.get('/private/admin/audit', params);
  }

  backups(): Observable<BackupView[]> {
    return this.session.get('/private/admin/backups');
  }

  generateBackup(): Observable<BackupView> {
    return this.session.send('POST', '/private/admin/backups', {});
  }

  downloadBackup(id: number): Observable<Blob> {
    return this.session.download(`/private/admin/backups/${id}/download`);
  }
}
