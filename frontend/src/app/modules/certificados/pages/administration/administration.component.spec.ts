/**
 * Archivo: administration.component.spec.ts. Modulo: certificados.
 * Pruebas basicas del panel de administracion: carga de secciones y creacion de usuario.
 */
import { HttpErrorResponse } from '@angular/common/http';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { of, throwError } from 'rxjs';
import { CertificadosModule } from '../../certificados.module';
import { AdministrationService } from '../../services/administration.service';
import { AdministrationComponent } from './administration.component';

describe('AdministrationComponent', () => {
  let fixture: ComponentFixture<AdministrationComponent>;
  let service: jasmine.SpyObj<AdministrationService>;

  const user = {
    id: 1, personId: 7606, personName: 'Administrador del Sistema', identification: 'ADMIN-SISTEMA',
    email: null, username: 'admin', status: 'ACTIVO', mustChangePassword: false, failedAttempts: 0,
    lockedUntil: null, lastAccess: null, roles: [{ id: 6, name: 'SUPERADMIN' }],
  };
  const role = {
    id: 6, name: 'SUPERADMIN', description: 'Superadmin', assignedPersons: 0,
    permissions: [{ id: 17, code: 'ADMIN_PANEL', description: 'Administración', status: 'ACTIVO' }],
  };

  beforeEach(async () => {
    service = jasmine.createSpyObj<AdministrationService>('AdministrationService', [
      'overview', 'users', 'roles', 'createRole', 'deleteRole', 'permissions', 'parameters', 'signers', 'templates',
      'catalogs', 'notifications', 'audit', 'backups', 'availablePersons', 'createUser', 'updateUserRoles',
      'updateUserStatus', 'resetPassword', 'updateRolePermissions', 'updateParameter', 'signerPersons',
      'createSigner', 'deactivateSigner', 'template', 'updateTemplate', 'upsertCatalogItem',
      'updateCatalogItem', 'importCatalogCsv', 'generateBackup', 'downloadBackup',
    ]);
    service.overview.and.returnValue(of({
      system: { schemaName: 'CERTIFICADOS', database: 'Oracle 21c', serverTime: '2026-12-26T14:00:00',
        timeZone: 'America/Guayaquil', dateFormat: 'dd/MM/yyyy (es-EC)', sessionTimeout: '15m',
        activeTemplateCode: 'CERTIFICADO_INVESTIGACION', activeTemplateVersion: 'v6',
        signerName: 'Patricia Cevallos', signerPosition: 'Directora de Investigación', signerStartDate: '2026-01-01' },
      counters: { totalUsers: 7, activeUsers: 7, inactiveUsers: 0, blockedUsers: 0, pendingPasswordChange: 6,
        totalRoles: 6, totalPermissions: 17, totalPersons: 16, totalProjects: 8, totalActivities: 30,
        totalParticipations: 40, totalRequests: 4, internalRequests: 3, externalRequests: 1, issuedCertificates: 1,
        pendingSignatures: 0, openCases: 1, closedCases: 0, totalCatalogItems: 15, totalBackups: 0,
        auditEvents: 10, auditEventsToday: 10, totalGroupedCertificates: 0 },
    }));
    service.users.and.returnValue(of([user as never]));
    service.roles.and.returnValue(of([role as never]));
    service.permissions.and.returnValue(of(role.permissions as never));
    service.parameters.and.returnValue(of([{ key: 'CERTIFICADO_PREFIJO', value: 'CERT',
      description: 'Prefijo', type: 'TEXTO', updatedAt: '2026-01-01T00:00:00', updatedBy: null } as never]));
    service.signers.and.returnValue(of([]));
    service.templates.and.returnValue(of([{ id: 1, code: 'CERTIFICADO_INVESTIGACION', name: 'Certificado',
      version: 'v6', status: 'ACTIVA', registeredAt: '2026-01-01T00:00:00', updatedAt: null, updatedBy: null,
      contentLength: 4200 } as never]));
    service.template.and.returnValue(of({ id: 1, code: 'CERTIFICADO_INVESTIGACION', name: 'Certificado',
      version: 'v6', status: 'ACTIVA', registeredAt: '2026-01-01T00:00:00', updatedAt: null, updatedBy: null,
      content: '<html>{{content}} {{footerNotice}} {{identifier}} {{density}}</html>' }));
    service.catalogs.and.returnValue(of([{ id: 1, code: 'DEPARTAMENTO', name: 'Departamentos', description: '',
      items: [{ id: 1, code: 'COMPUTACION', value: 'Computación', order: 1, status: 'ACTIVO' }] } as never]));
    service.notifications.and.returnValue(of({ totalSigned: 0, unreadNotices: 0, pendingSignatures: 0, notices: [] }));
    service.audit.and.returnValue(of({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    service.backups.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        { provide: OAuthService, useValue: {} },
        { provide: AdministrationService, useValue: service },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(AdministrationComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  });

  it('loads all administration sections on init', () => {
    const component = fixture.componentInstance;
    expect(component.users.length).toBe(1);
    expect(component.roles.length).toBe(1);
    expect(component.permissions.length).toBe(1);
    expect(component.parameters.length).toBe(1);
    expect(component.catalogs.length).toBe(1);
    expect(component.selectedCatalog?.code).toBe('DEPARTAMENTO');
    expect(component.selectedTemplateId).toBe(1);
    expect(component.templateForm.controls.content.value).toContain('{{content}}');
    expect(component.roleNames(component.users[0])).toBe('Superadministrador');
    expect(component.roles[0].label).toBe('Superadministrador');
    expect(component.overview?.counters.totalUsers).toBe(7);
    expect(component.overview?.system.timeZone).toBe('America/Guayaquil');
    expect(component.parameterGroups.length).toBe(1);
    expect(component.parameterGroups[0].items[0].label).toBe('Prefijo del identificador de certificados');
  });

  it('deletes only roles without assigned persons and protects SUPERADMIN', () => {
    const component = fixture.componentInstance;
    const unused = { ...role, id: 7, name: 'SOPORTE', label: 'SOPORTE', assignedPersons: 0 };
    const assigned = { ...role, id: 1, name: 'DOCENTE', label: 'Docente', assignedPersons: 3 };
    const superAdmin = { ...role, id: 6, name: 'SUPERADMIN', label: 'Superadministrador', assignedPersons: 0 };
    expect(component.canDeleteRole(unused as never)).toBeTrue();
    expect(component.canDeleteRole(assigned as never)).toBeFalse();
    expect(component.canDeleteRole(superAdmin as never)).toBeFalse();

    component.openDeleteRoleDialog(assigned as never);
    expect(component.roleDeleteDialogVisible).toBeFalse();
    expect(component.roleToDelete).toBeNull();

    service.deleteRole.and.returnValue(of(void 0));
    component.openDeleteRoleDialog(unused as never);
    expect(component.roleDeleteDialogVisible).toBeTrue();
    component.roleEditForm.controls.roleId.setValue(7);
    component.confirmDeleteRole();
    expect(service.deleteRole).toHaveBeenCalledOnceWith(7);
    expect(component.feedbackSuccess).toContain('eliminado');
    expect(component.roleDeleteDialogVisible).toBeFalse();
    expect(component.roleToDelete).toBeNull();
    expect(component.roleEditForm.controls.roleId.value).toBeNull();
    expect(service.roles).toHaveBeenCalledTimes(2);
  });

  it('shows delete role errors inside the dialog and refreshes role counters', () => {
    const component = fixture.componentInstance;
    const unused = { ...role, id: 7, name: 'SOPORTE', label: 'SOPORTE', assignedPersons: 0 };
    service.deleteRole.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { message: 'No se puede eliminar el rol SOPORTE: tiene 1 persona(s) o usuario(s) asignados.' },
    })));

    component.openDeleteRoleDialog(unused as never);
    component.confirmDeleteRole();

    expect(component.roleDeleteError).toContain('tiene 1 persona(s)');
    expect(component.roleDeleteDialogVisible).toBeTrue();
    expect(component.roleDeleteLoading).toBeFalse();
    expect(service.roles).toHaveBeenCalledTimes(2);

    component.cancelDeleteRole();
    expect(component.roleDeleteDialogVisible).toBeFalse();
    expect(component.roleToDelete).toBeNull();
    expect(component.roleDeleteError).toBe('');
  });

  it('creates a role and selects it for permission assignment', () => {
    service.createRole.and.returnValue(of({ ...role, id: 7, name: 'SOPORTE', label: 'SOPORTE',
      description: 'Soporte', permissions: [] } as never));
    const component = fixture.componentInstance;
    component.newRoleForm.setValue({ name: 'soporte', description: 'Soporte' });
    component.createRole();
    expect(service.createRole).toHaveBeenCalledOnceWith('SOPORTE', 'Soporte');
    expect(component.feedbackSuccess).toContain('SOPORTE');
    expect(component.roleEditForm.controls.roleId.value).toBe(7);
  });

  it('loads role permissions in Spanish and shows detailed help', () => {
    const component = fixture.componentInstance;
    component.roleEditForm.controls.roleId.setValue(6);
    expect(component.isPermissionSelected(17)).toBeTrue();

    component.togglePermission(17, false);
    expect(component.isPermissionSelected(17)).toBeFalse();
    component.togglePermission(17, true);
    expect(component.isPermissionSelected(17)).toBeTrue();

    component.openPermissionInfo(component.permissions[0]);
    fixture.detectChanges();
    expect(component.permissionInfoVisible).toBeTrue();
    expect(component.permissionTitle(component.permissions[0])).toBe('Administración');
    expect(component.permissionHelp('ADMIN_PANEL')).toContain('panel de administración');
    expect(fixture.nativeElement.querySelector('.permission-dialog')?.textContent).toContain('ADMIN_PANEL');
  });

  it('creates a user with the form values and refreshes the list', () => {
    service.createUser.and.returnValue(of(user as never));
    const component = fixture.componentInstance;
    component.userForm.setValue({ personId: 7505, username: 'fernando.jacome', password: 'Demo2026*',
      mustChangePassword: true, roleIds: [3] });
    component.createUser();
    expect(service.createUser).toHaveBeenCalledOnceWith({
      personId: 7505, username: 'fernando.jacome', password: 'Demo2026*', mustChangePassword: true, roleIds: [3],
    });
    expect(component.feedbackSuccess).toContain('creado correctamente');
    expect(service.users).toHaveBeenCalledTimes(2);
    expect(service.roles).toHaveBeenCalledTimes(2);
  });

  it('reads the selected signer image and stores the base64 value', () => {
    const component = fixture.componentInstance;
    const reader = {
      result: 'data:image/png;base64,AAA',
      onload: null as null | (() => void),
      onerror: null as null | (() => void),
      readAsDataURL: jasmine.createSpy('readAsDataURL'),
    };
    spyOn(window, 'FileReader').and.returnValue(reader as unknown as FileReader);
    const file = { name: 'firma.png', size: 1024, type: 'image/png' } as unknown as File;
    component.onSignerFileSelected({ target: { files: [file] } } as unknown as Event);
    expect(reader.readAsDataURL).toHaveBeenCalledWith(file);
    reader.onload?.();
    expect(component.signerForm.controls.imageBase64.value).toBe('data:image/png;base64,AAA');
    expect(component.signerFileName).toContain('firma.png');
  });

  it('does not call the backend with an incomplete user form', () => {
    const component = fixture.componentInstance;
    component.createUser();
    expect(service.createUser).not.toHaveBeenCalled();
    expect(component.feedbackError).toContain('Completa persona');
  });

  it('runs user, role and permission actions', () => {
    const component = fixture.componentInstance;
    service.updateUserRoles.and.returnValue(of(user as never));
    component.openRolesDialog(user as never);
    component.userRolesForm.controls.roleIds.setValue([6]);
    component.saveUserRoles();
    expect(service.updateUserRoles).toHaveBeenCalledWith(1, [6]);
    expect(component.rolesDialogVisible).toBeFalse();

    service.updateUserStatus.and.returnValue(of(user as never));
    component.toggleUserStatus(user as never);
    expect(service.updateUserStatus).toHaveBeenCalledWith(1, 'INACTIVO');

    service.resetPassword.and.returnValue(of({ username: 'admin', temporaryPassword: 'Temp123*' } as never));
    component.resetUserPassword(user as never);
    expect(component.feedbackSuccess).toContain('Temp123*');

    service.availablePersons.and.returnValue(of([]));
    component.personSearch = 'nadie';
    component.searchPersons();
    expect(component.feedbackError).toContain('No hay personas');
    service.availablePersons.and.returnValue(of([{ personId: 7505, identification: 'ID', fullName: 'Ana Pérez' } as never]));
    component.searchPersons();
    expect(component.userForm.controls.personId.value).toBe(7505);

    service.updateRolePermissions.and.returnValue(of(role as never));
    component.roleEditForm.controls.permissionIds.setValue([17]);
    component.saveRolePermissions();
    expect(component.feedbackError).toContain('Selecciona un rol');
    component.roleEditForm.controls.roleId.setValue(6);
    component.saveRolePermissions();
    expect(service.updateRolePermissions).toHaveBeenCalledWith(6, [17]);
    expect(component.feedbackSuccess).toContain('Permisos del rol');
  });

  it('runs signer, template, catalog, parameter, audit and backup actions', () => {
    const component = fixture.componentInstance;
    service.signerPersons.and.returnValue(of([{ personId: 7606, identification: 'ID', fullName: 'Patricia' } as never]));
    component.signerSearch = 'Patricia';
    component.searchSignerPersons();
    expect(component.signerForm.controls.personId.value).toBe(7606);
    component.onSignerFileSelected({ target: { files: [] } } as unknown as Event);
    component.onSignerFileSelected({ target: { files: [{ type: 'text/plain', size: 10 }] } } as unknown as Event);
    expect(component.feedbackError).toContain('PNG o JPEG');
    component.onSignerFileSelected({ target: { files: [{ type: 'image/png', size: 6 * 1024 * 1024 }] } } as unknown as Event);
    expect(component.feedbackError).toContain('5 MB');
    component.createSigner();
    expect(component.feedbackError).toContain('Selecciona persona');
    component.signerForm.setValue({ personId: 7606, position: 'Directora', startDate: '2026-01-01',
      contentType: 'image/png', imageBase64: 'AAA' });
    service.createSigner.and.returnValue(of({ personName: 'Patricia' } as never));
    component.createSigner();
    expect(component.feedbackSuccess).toContain('Patricia');
    service.deactivateSigner.and.returnValue(of({} as never));
    component.deactivateSigner({ id: 1 } as never);
    expect(component.feedbackSuccess).toContain('Vigencia del firmante');

    component.selectedTemplateId = 1;
    component.templateForm.setValue({ version: '', content: '' });
    component.saveTemplate();
    expect(component.feedbackError).toContain('obligatorios');
    component.templateForm.setValue({ version: 'v7', content: '<p>{{content}}</p>' });
    service.updateTemplate.and.returnValue(of({ code: 'CERTIFICADO_INVESTIGACION', version: 'v7' } as never));
    component.saveTemplate();
    expect(component.feedbackSuccess).toContain('v7');

    const catalog = component.catalogs[0];
    component.selectedCatalog = catalog;
    component.editingItemId = null;
    component.catalogForm.setValue({ code: 'nuevo', value: 'Valor', order: 2, status: 'ACTIVO' });
    service.upsertCatalogItem.and.returnValue(of(catalog as never));
    component.saveCatalogItem();
    expect(service.upsertCatalogItem).toHaveBeenCalled();
    component.editCatalogItem(catalog.items[0] as never);
    expect(component.catalogForm.controls.code.disabled).toBeTrue();
    service.updateCatalogItem.and.returnValue(of(catalog as never));
    component.catalogForm.controls.value.setValue('Otro');
    component.saveCatalogItem();
    expect(service.updateCatalogItem).toHaveBeenCalled();
    component.cancelItemEdit();
    expect(component.editingItemId).toBeNull();
    component.importForm.setValue({ csv: '' });
    component.importCatalog();
    expect(component.feedbackError).toContain('CSV');
    component.importForm.setValue({ csv: 'CODIGO,VALOR' });
    service.importCatalogCsv.and.returnValue(of({ inserted: 1, updated: 2, total: 3 } as never));
    component.importCatalog();
    expect(component.feedbackSuccess).toContain('Importación completada');

    component.selectedCatalog = null;
    component.saveCatalogItem();
    component.importCatalog();

    const parameter = component.parameters[0];
    component.onParameterInput(parameter.key, { target: { value: 'CERTX' } } as unknown as Event);
    component.onParameterBooleanChange('OTRO', 'true');
    service.updateParameter.and.returnValue(of({ ...parameter, key: 'CERTIFICADO_PREFIJO', value: 'CERTX' } as never));
    component.saveParameter(parameter);
    expect(service.updateParameter).toHaveBeenCalledWith('CERTIFICADO_PREFIJO', 'CERTX');
    expect(component.feedbackSuccess).toContain('actualizada');

    component.auditPage = { items: [], page: 1, size: 20, totalElements: 40, totalPages: 2 };
    component.auditPageIndex = 1;
    component.auditPrevious();
    expect(service.audit).toHaveBeenCalled();
    component.auditPageIndex = 0;
    component.auditNext();
    component.auditPage = null;
    component.auditNext();

    service.generateBackup.and.returnValue(of({ id: 9, fileName: 'respaldo.zip', sizeBytes: 2048 } as never));
    component.generateBackup();
    expect(component.feedbackSuccess).toContain('respaldo.zip');
    service.downloadBackup.and.returnValue(of(new Blob(['x']) as never));
    spyOn(URL, 'createObjectURL').and.returnValue('blob:respaldo');
    spyOn(URL, 'revokeObjectURL');
    spyOn(HTMLAnchorElement.prototype, 'click');
    component.downloadBackup({ id: 9, fileName: 'respaldo.zip', sizeBytes: 10, generatedAt: '', username: null,
      status: 'GENERADO', observation: null });
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:respaldo');
  });


  it('shows error feedback when loaders fail or errors are not HttpErrorResponse', () => {
    const component = fixture.componentInstance;
    service.roles.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500, error: { message: 'Fallo roles' } })));
    component.loadRoles();
    expect(component.feedbackError).toBe('Fallo roles');

    service.overview.and.returnValue(throwError(() => new Error('sin detalle')));
    component.loadOverview();
    expect(component.feedbackError).toContain('No se pudo completar');
    component.clearFeedback();
    expect(component.feedbackError).toBe('');
  });

  it('handles permission toggle removal and role label fallback helpers', () => {
    const component = fixture.componentInstance;
    component.roleEditForm.controls.permissionIds.setValue([17]);
    component.togglePermission(17, false);
    expect(component.roleEditForm.controls.permissionIds.value).toEqual([]);
    component.togglePermission(17, true);
    component.togglePermission(17, true);
    expect(component.roleEditForm.controls.permissionIds.value).toEqual([17]);
    expect(component.roleLabel('SOPORTE')).toBe('SOPORTE');
    service.signerPersons.and.returnValue(of([]));
    component.searchSignerPersons();
    expect(component.signerPersons).toEqual([]);
    component.selectedCatalog = null;
    component.selectCatalog('INEXISTENTE');
    expect(component.selectedCatalog).toBeNull();
  });

});
