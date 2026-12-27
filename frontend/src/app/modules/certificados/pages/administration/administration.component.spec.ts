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
      'createSigner', 'updateSigner', 'deactivateSigner', 'template', 'updateTemplate', 'upsertCatalogItem',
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
    expect(component.selectedTemplateId).toBeNull();
    expect(component.templateDialogVisible).toBeFalse();
    component.openTemplate(component.templates[0]);
    fixture.detectChanges();
    expect(component.selectedTemplateId).toBe(1);
    expect(component.templateDialogVisible).toBeTrue();
    expect(component.templateForm.controls.content.value).toContain('{{content}}');
    component.closeTemplateDialog();
    expect(component.templateDialogVisible).toBeFalse();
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

  it('creates a role from the modal and opens permission editing separately', () => {
    service.createRole.and.returnValue(of({ ...role, id: 7, name: 'SOPORTE', label: 'SOPORTE',
      description: 'Soporte', permissions: [] } as never));
    const component = fixture.componentInstance;
    component.openCreateRoleDialog();
    component.newRoleForm.setValue({ name: 'soporte', description: 'Soporte' });
    component.createRole();
    expect(service.createRole).toHaveBeenCalledOnceWith('SOPORTE', 'Soporte');
    expect(component.feedbackSuccess).toContain('SOPORTE');
    expect(component.roleDialogVisible).toBeFalse();
    component.openRolePermissionsDialog({ ...role, id: 7, name: 'SOPORTE', label: 'SOPORTE', permissions: [] } as never);
    expect(component.roleDialogMode).toBe('edit');
    expect(component.roleEditForm.controls.roleId.value).toBe(7);
    expect(component.roleDialogVisible).toBeTrue();
    component.closeRoleDialog();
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

  it('validates and reads the selected .p12 file', () => {
    const component = fixture.componentInstance;
    component.onSignerP12FileSelected({ target: { files: [] } } as unknown as Event);
    component.onSignerP12FileSelected({ target: { files: [{ name: 'firma.txt', size: 10 }] } } as unknown as Event);
    expect(component.feedbackError).toContain('.p12');
    component.onSignerP12FileSelected({ target: { files: [{ name: 'firma.p12', size: 2 * 1024 * 1024 }] } } as unknown as Event);
    expect(component.feedbackError).toContain('1 MB');

    const reader = {
      result: 'data:application/x-pkcs12;base64,BBB',
      onload: null as null | (() => void),
      onerror: null as null | (() => void),
      readAsDataURL: jasmine.createSpy('readAsDataURL'),
    };
    const fileReader = spyOn(window, 'FileReader').and.returnValue(reader as unknown as FileReader);
    const file = { name: 'directora.p12', size: 2048 } as unknown as File;
    component.signerRemoveP12 = true;
    component.onSignerP12FileSelected({ target: { files: [file] } } as unknown as Event);
    expect(fileReader).toHaveBeenCalled();
    reader.onload?.();
    expect(component.signerP12Base64).toBe('data:application/x-pkcs12;base64,BBB');
    expect(component.signerP12FileName).toContain('directora.p12');
    expect(component.signerRemoveP12).toBeFalse();

    const errorReader = {
      result: null,
      onload: null as null | (() => void),
      onerror: null as null | (() => void),
      readAsDataURL: jasmine.createSpy('readAsDataURL'),
    };
    fileReader.and.returnValue(errorReader as unknown as FileReader);
    component.onSignerP12FileSelected({ target: { files: [file] } } as unknown as Event);
    errorReader.onerror?.();
    expect(component.feedbackError).toContain('No se pudo leer el archivo .p12');
  });

  it('edits the active signer, updates person and electronic signature', () => {
    const component = fixture.componentInstance;
    const signer = {
      id: 5, personId: 7602, personName: 'Patricia Cevallos', position: 'Directora',
      startDate: '2026-01-01', endDate: null, status: 'ACTIVO', contentType: 'image/png', imageBytes: 1200,
      registeredAt: '2026-01-01T00:00:00',
      electronicSignature: {
        alias: 'firma', holder: 'Patricia Cevallos', issuer: 'BCE', serial: 'AB',
        fingerprint: 'ABC123', validFrom: '2026-01-01', validTo: '2027-01-01',
        registeredAt: '2026-02-01T00:00:00',
      },
    };
    component.signers = [signer];
    component.openSignerEdit(signer as never);
    expect(component.editingSignerId).toBe(5);
    expect(component.signerPersons.length).toBe(1);
    expect(component.currentEditingElectronicSignature()?.holder).toBe('Patricia Cevallos');
    expect(component.signerForm.controls.imageBase64.hasError('required')).toBeFalse();

    component.signerForm.controls.position.setValue('');
    component.updateSigner();
    expect(component.feedbackError).toContain('cargo');

    component.signerForm.controls.position.setValue('Directora de Investigación');
    component.signerP12Base64 = 'data:application/x-pkcs12;base64,BBB';
    component.signerP12Password = '';
    component.updateSigner();
    expect(component.feedbackError).toContain('contraseña');

    component.signerP12Password = 'clave';
    service.updateSigner.and.returnValue(of({ personName: 'Patricia Cevallos' } as never));
    component.saveSigner();
    expect(service.updateSigner).toHaveBeenCalledWith(5, {
      personId: 7602, newPerson: null, position: 'Directora de Investigación', startDate: '2026-01-01',
      contentType: null, imageBase64: null,
      electronicSignature: { base64: 'data:application/x-pkcs12;base64,BBB', password: 'clave' },
      removeElectronicSignature: false,
    });
    expect(component.feedbackSuccess).toContain('actualizado');
    expect(component.editingSignerId).toBeNull();
    expect(component.currentEditingElectronicSignature()).toBeNull();
    expect(component.signerForm.controls.imageBase64.hasError('required')).toBeTrue();
  });

  it('cancels edit, removes the current electronic signature and saves a new signer person', () => {
    const component = fixture.componentInstance;
    const signer = {
      id: 5, personId: 7602, personName: 'Patricia', position: 'Directora', startDate: '2026-01-01',
      endDate: null, status: 'ACTIVO', contentType: 'image/png', imageBytes: 10,
      registeredAt: '2026-01-01T00:00:00',
      electronicSignature: { holder: 'Patricia', fingerprint: 'AB', validTo: '2027-01-01' },
    };
    component.signers = [signer as never];
    component.openSignerEdit(signer as never);
    component.signerForm.controls.personId.setValue(null);
    component.updateSigner();
    expect(component.feedbackError).toContain('persona firmante');
    component.openSignerEdit(signer as never);
    component.signerPersonMode = 'new';
    component.updateSigner();
    expect(component.feedbackError).toContain('nueva persona');
    component.signerPersonMode = 'existing';
    component.signerRemoveP12 = true;
    service.updateSigner.and.returnValue(of({ personName: 'Patricia' } as never));
    component.updateSigner();
    expect((service.updateSigner.calls.mostRecent().args[1] as { removeElectronicSignature: boolean })
      .removeElectronicSignature).toBeTrue();
    service.updateSigner.calls.reset();

    component.openSignerEdit(signer as never);
    component.cancelSignerEdit();
    expect(component.editingSignerId).toBeNull();
    component.updateSigner();
    expect(service.updateSigner).not.toHaveBeenCalled();

    component.signerPersonMode = 'existing';
    component.createSigner();
    expect(component.feedbackError).toContain('Selecciona persona');
    component.signerPersonMode = 'new';
    component.createSigner();
    expect(component.feedbackError).toContain('nueva persona');
    component.signerForm.setValue({
      personId: null, position: 'Directora', startDate: '2026-01-01', contentType: 'image/png', imageBase64: 'AAA',
    });
    component.signerNewPersonForm.setValue({
      identification: '1712345678', firstNames: 'Ana', lastNames: 'Pérez',
      teacherId: ' t-1 ', email: 'ana@espe.edu.ec', department: ' UGI ',
    });
    component.signerP12Base64 = 'data:application/x-pkcs12;base64,BBB';
    component.signerP12Password = '';
    component.createSigner();
    expect(component.feedbackError).toContain('contraseña');
    component.signerP12Password = 'clave';
    service.createSigner.and.returnValue(of({ personName: 'Ana Pérez' } as never));
    component.saveSigner();
    expect(service.createSigner).toHaveBeenCalledWith({
      personId: null,
      newPerson: {
        identification: '1712345678', teacherId: 't-1', firstNames: 'Ana', lastNames: 'Pérez',
        email: 'ana@espe.edu.ec', department: 'UGI',
      },
      position: 'Directora', startDate: '2026-01-01', contentType: 'image/png', imageBase64: 'AAA',
      electronicSignature: { base64: 'data:application/x-pkcs12;base64,BBB', password: 'clave' },
    });
    expect(component.feedbackSuccess).toContain('Ana Pérez');
    expect(component.signerPersonMode).toBe('existing');

    component.openSignerEdit(signer as never);
    component.signerForm.controls.personId.setValue(null);
    component.updateSigner();
    expect(component.feedbackError).toContain('persona firmante');
    component.cancelSignerEdit();
    service.createSigner.calls.reset();
    component.signerPersonMode = 'existing';
    component.signerForm.setValue({
      personId: 7602, position: 'Directora', startDate: '2026-01-01', contentType: 'image/png', imageBase64: 'AAA',
    });
    component.createSigner();
    expect(service.createSigner).toHaveBeenCalledWith(jasmine.objectContaining({ personId: 7602, newPerson: null }));
  });

  it('opens the unified dialogs, keeps state while saving and restores focus', () => {
    const component = fixture.componentInstance;
    document.body.appendChild(fixture.nativeElement);
    const trigger = document.createElement('button');
    document.body.appendChild(trigger);
    const event = { currentTarget: trigger } as unknown as Event;
    component.showUserPassword = true;
    component.openNewUserDialog(event);
    expect(component.userDialogVisible).toBeTrue();
    expect(component.showUserPassword).toBeFalse();
    component.userSaving = true;
    component.closeUserDialog();
    expect(component.userDialogVisible).toBeTrue();
    component.userSaving = false;
    component.closeUserDialog();
    expect(component.userDialogVisible).toBeFalse();
    component.restoreDialogFocus();
    expect(document.activeElement).toBe(trigger);
    component.openCreateRoleDialog(event);
    expect(component.roleDialogVisible).toBeTrue();
    expect(component.roleDialogMode).toBe('create');
    component.roleSaving = true;
    component.closeRoleDialog();
    expect(component.roleDialogVisible).toBeTrue();
    component.roleSaving = false;
    component.closeRoleDialog();
    component.selectedRoleLabel();
    component.roleEditForm.controls.roleId.setValue(6);
    expect(component.selectedRoleLabel()).toBe('Superadministrador');
    component.openNewSignerDialog(event);
    expect(component.signerDialogVisible).toBeTrue();
    component.cancelSignerEdit();
    expect(component.signerDialogVisible).toBeFalse();
    component.openNewCatalogItemDialog(event);
    expect(component.catalogItemDialogVisible).toBeTrue();
    component.cancelItemEdit();
    expect(component.catalogItemDialogVisible).toBeFalse();
    component.openCsvDialog(event);
    expect(component.csvDialogVisible).toBeTrue();
    component.importSaving = true;
    component.closeCsvDialog();
    expect(component.csvDialogVisible).toBeTrue();
    component.importSaving = false;
    component.closeCsvDialog();
    expect(component.csvDialogVisible).toBeFalse();
    component.openPermissionInfo(component.permissions[0], event);
    expect(component.permissionInfoVisible).toBeTrue();
    component.permissionInfoVisible = false;
    component.restoreDialogFocus();
    component.openSignerEdit({ id: 1, personId: 7602, personName: 'Patricia', position: 'Directora',
      startDate: '2026-01-01', endDate: null, status: 'ACTIVO', contentType: 'image/png', imageBytes: 10,
      registeredAt: '2026-01-01T00:00:00', electronicSignature: null } as never, event);
    expect(component.signerDialogVisible).toBeTrue();
    component.cancelSignerEdit();
    trigger.remove();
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
    expect(component.hasParameterChanges()).toBeFalse();
    component.saveParameters();
    expect(service.updateParameter).not.toHaveBeenCalled();
    component.onParameterInput(parameter.key, { target: { value: 'CERTX' } } as unknown as Event);
    expect(component.hasParameterChanges()).toBeTrue();
    expect(component.dirtyParameterCount()).toBe(1);
    component.onParameterBooleanChange('OTRO', 'true');
    component.discardParameterChanges();
    expect(component.hasParameterChanges()).toBeFalse();
    component.onParameterInput(parameter.key, { target: { value: 'CERTX' } } as unknown as Event);
    service.updateParameter.and.returnValue(of({ ...parameter, key: 'CERTIFICADO_PREFIJO', value: 'CERTX' } as never));
    component.saveParameters();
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

  it('filters and paginates administration tables', () => {
    const component = fixture.componentInstance;
    component.userQuery = 'admin'; expect(component.filteredUsers.length).toBe(1);
    component.userStatusFilter = 'INACTIVO'; expect(component.filteredUsers.length).toBe(0);
    component.userStatusFilter = 'TODOS'; component.userRoleFilter = 6; expect(component.filteredUsers.length).toBe(1);
    component.userRoleFilter = null; component.userPendingOnly = true; expect(component.filteredUsers.length).toBe(0);
    component.userPendingOnly = false;
    component.roleQuery = 'super'; expect(component.filteredRoles.length).toBe(1);
    component.notifications = { totalSigned: 1, unreadNotices: 1, pendingSignatures: 0, notices: [
      { requestId: 1, caseId: 2, applicantName: 'Ana', analystName: 'Luis', identifier: 'CERT-1',
        confirmedAt: '2026-01-01T10:00:00', readByAnalyst: false },
      { requestId: 2, caseId: 3, applicantName: 'Beto', analystName: 'Luis', identifier: 'CERT-2',
        confirmedAt: '2026-01-02T10:00:00', readByAnalyst: true }] };
    component.notificationReadFilter = 'PENDIENTE'; expect(component.filteredNotices.length).toBe(1);
    component.notificationQuery = 'beto'; component.notificationReadFilter = 'TODOS';
    expect(component.filteredNotices.length).toBe(1);
    component.onNoticesPage({ page: 1, rows: 10 }); expect(component.notificationPage).toBe(2);
    component.onAuditPageSize({ target: { value: '50' } } as unknown as Event);
    expect(component.auditPageSize).toBe(50);
    component.auditForm.setValue({ action: 'LOGIN_OK', username: 'admin', from: '', to: '' });
    component.clearAuditFilters(); expect(component.auditForm.controls.action.value).toBe('');
    component.backupStatusFilter = 'ERROR'; expect(component.filteredBackups.length).toBe(0);
    component.selectedCatalog = component.catalogs[0]; component.catalogItemQuery = 'comp';
    expect(component.filteredCatalogItems.length).toBe(1);
    component.onUsersPage({ page: 1, rows: 20 }); expect(component.userPageSize).toBe(20);
    component.onRolesPage({ page: 0, rows: 10 }); expect(component.rolePage).toBe(1);
    component.onSignersPage({ page: 0, rows: 10 }); component.onTemplatesPage({ page: 0, rows: 10 });
    component.onCatalogPage({ page: 0, rows: 10 }); component.onBackupsPage({ page: 0, rows: 10 });
    expect(component.roleFilterOptions.length).toBe(2);
  });

  it('toggles inline role selections for new and existing users', () => {
    const component = fixture.componentInstance;
    component.userForm.controls.roleIds.setValue([]);
    component.toggleNewUserRole(3, true);
    component.toggleNewUserRole(3, true);
    expect(component.isNewUserRoleSelected(3)).toBeTrue();
    expect(component.selectedNewUserRoleCount()).toBe(1);
    component.toggleNewUserRole(3, false);
    expect(component.isNewUserRoleSelected(3)).toBeFalse();
    component.userRolesForm.controls.roleIds.setValue([6]);
    expect(component.isUserRoleSelected(6)).toBeTrue();
    expect(component.selectedUserRoleCount()).toBe(1);
    component.toggleUserRole(6, false);
    expect(component.selectedUserRoleCount()).toBe(0);
  });

  it('reloads parameters after a partial save failure', () => {
    const component = fixture.componentInstance;
    const parameter = component.parameters[0];
    component.onParameterInput(parameter.key, { target: { value: 'OTRO' } } as unknown as Event);
    service.updateParameter.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 500, error: { message: 'Fallo al guardar' },
    })));
    service.parameters.calls.reset();
    component.saveParameters();
    expect(component.feedbackError).toBe('Fallo al guardar');
    expect(service.parameters).toHaveBeenCalled();
    expect(component.hasParameterChanges()).toBeFalse();
  });

});
