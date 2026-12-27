/**
 * Archivo: administration.component.ts. Modulo: certificados.
 * Panel de administracion: usuarios/roles, firmante, plantilla, catalogos, parametros, notificaciones, auditoria y respaldo.
 */
import { Component, DestroyRef, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { forkJoin } from 'rxjs';
import { AdministrationService } from '../../services/administration.service';
import {
  AdminPermission, AdminRole, AdminUser, AuditPage, AvailablePerson, BackupView, Catalog, CatalogItem,
  SignerElectronicSignature, SignerNewPerson, SignerP12Upload, SignerPerson, SignerSummary, SystemOverview,
  SystemParameter, TemplateDetail, TemplateSummary,
} from '../../interfaces/administration.interface';
import { permissionHelp, permissionOrder, roleLabel } from '../../models/permission-catalog';
import { PARAMETER_GROUPS, parameterHelp, parameterLabel } from '../../models/parameter-catalog';

interface ParameterItemView extends SystemParameter {
  label: string;
  help: string;
}

interface ParameterGroupView {
  key: string;
  title: string;
  description: string;
  items: ParameterItemView[];
}

@Component({
  selector: 'app-administration',
  templateUrl: './administration.component.html',
  styleUrls: ['./administration.component.scss'],
})
export class AdministrationComponent implements OnInit {

  feedbackSuccess = '';
  feedbackError = '';
  readonly loading = {
    overview: false, users: false, roles: false, signers: false, templates: false, catalogs: false,
    parameters: false, notifications: false, audit: false, backups: false,
  };
  userDialogVisible = false;
  userSaving = false;
  roleDialogVisible = false;
  roleSaving = false;
  roleDialogMode: 'create' | 'edit' = 'create';
  signerDialogVisible = false;
  signerSaving = false;
  templateDialogVisible = false;
  templateSaving = false;
  catalogItemDialogVisible = false;
  catalogSaving = false;
  csvDialogVisible = false;
  importSaving = false;
  savingParameters = false;
  backupGenerating = false;
  private lastDialogTrigger?: HTMLElement;
  overview: SystemOverview | null = null;
  readonly booleanOptions = [
    { label: 'Activado', value: 'true' },
    { label: 'Desactivado', value: 'false' },
  ];
  readonly userStatusOptions = [
    { label: 'Todos los estados', value: 'TODOS' },
    { label: 'Activo', value: 'ACTIVO' },
    { label: 'Inactivo', value: 'INACTIVO' },
    { label: 'Bloqueado', value: 'BLOQUEADO' },
  ];
  readonly catalogStatusOptions = [
    { label: 'Todos los estados', value: null as string | null },
    { label: 'Activo', value: 'ACTIVO' as string | null },
    { label: 'Inactivo', value: 'INACTIVO' as string | null },
  ];
  readonly activeStatusOptions = ['ACTIVO', 'INACTIVO'];
  readonly notificationReadOptions = [
    { label: 'Todas', value: 'TODOS' },
    { label: 'Leídas', value: 'LEIDO' },
    { label: 'Pendientes', value: 'PENDIENTE' },
  ];
  readonly backupStatusOptions = [
    { label: 'Todos los estados', value: null as string | null },
    { label: 'Generado', value: 'GENERADO' as string | null },
    { label: 'Error', value: 'ERROR' as string | null },
  ];
  roleFilterOptions: { label: string; id: number | null }[] = [{ label: 'Todos los roles', id: null }];

  users: AdminUser[] = [];
  roles: AdminRole[] = [];
  permissions: AdminPermission[] = [];
  availablePersons: AvailablePerson[] = [];
  personSearch = '';
  userForm = new FormGroup({
    personId: new FormControl<number | null>(null, Validators.required),
    username: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^[a-z0-9._-]{3,60}$/)],
    }),
    password: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(8), Validators.maxLength(100)],
    }),
    mustChangePassword: new FormControl<boolean>(true, { nonNullable: true }),
    roleIds: new FormControl<number[]>([], { nonNullable: true }),
  });
  rolesDialogVisible = false;
  showUserPassword = false;
  selectedUser: AdminUser | null = null;
  userRolesForm = new FormGroup({
    roleIds: new FormControl<number[]>([], { nonNullable: true }),
  });
  roleEditForm = new FormGroup({
    roleId: new FormControl<number | null>(null, Validators.required),
    permissionIds: new FormControl<number[]>([], { nonNullable: true }),
  });
  newRoleForm = new FormGroup({
    name: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^[A-Za-z_]{3,50}$/)],
    }),
    description: new FormControl<string>('', { nonNullable: true, validators: [Validators.maxLength(255)] }),
  });
  permissionInfoVisible = false;
  selectedPermission: AdminPermission | null = null;
  roleDeleteDialogVisible = false;
  roleToDelete: AdminRole | null = null;
  roleDeleteError = '';
  roleDeleteLoading = false;

  signers: SignerSummary[] = [];
  signerPersons: SignerPerson[] = [];
  signerSearch = '';
  signerFileName = '';
  signerPersonMode: 'existing' | 'new' = 'existing';
  editingSignerId: number | null = null;
  signerP12FileName = '';
  signerP12Base64 = '';
  signerP12Password = '';
  signerRemoveP12 = false;
  showSignerP12Password = false;
  signerForm = new FormGroup({
    personId: new FormControl<number | null>(null, Validators.required),
    position: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(3), Validators.maxLength(150)],
    }),
    startDate: new FormControl<string>('', { nonNullable: true, validators: [Validators.required] }),
    contentType: new FormControl<string>('', { nonNullable: true }),
    imageBase64: new FormControl<string>('', { nonNullable: true, validators: [Validators.required] }),
  });
  signerNewPersonForm = new FormGroup({
    identification: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^[A-Za-z0-9._-]{3,20}$/)],
    }),
    firstNames: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(2), Validators.maxLength(150)],
    }),
    lastNames: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(2), Validators.maxLength(150)],
    }),
    teacherId: new FormControl<string>('', { nonNullable: true, validators: [Validators.maxLength(50)] }),
    email: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.email, Validators.maxLength(255)],
    }),
    department: new FormControl<string>('', { nonNullable: true, validators: [Validators.maxLength(150)] }),
  });

  templates: TemplateSummary[] = [];
  selectedTemplateId: number | null = null;
  templateCode = '';
  templateName = '';
  templateForm = new FormGroup({
    version: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(30)],
    }),
    content: new FormControl<string>('', { nonNullable: true, validators: [Validators.required] }),
  });

  catalogs: Catalog[] = [];
  selectedCatalogCode = '';
  selectedCatalog: Catalog | null = null;
  editingItemId: number | null = null;
  catalogForm = new FormGroup({
    code: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^\w{1,60}$/)],
    }),
    value: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(255)],
    }),
    order: new FormControl<number>(0, { nonNullable: true, validators: [Validators.min(0)] }),
    status: new FormControl<string>('ACTIVO', { nonNullable: true }),
  });
  importForm = new FormGroup({
    csv: new FormControl<string>('', { nonNullable: true, validators: [Validators.required] }),
  });

  parameters: SystemParameter[] = [];
  parameterEdits: Record<string, string> = {};
  parameterGroups: ParameterGroupView[] = [];

  notifications: {
    totalSigned: number; unreadNotices: number; pendingSignatures: number;
    notices: { requestId: number; caseId: number; applicantName: string; analystName: string;
      identifier: string; confirmedAt: string; readByAnalyst: boolean }[];
  } | null = null;

  auditPage: AuditPage | null = null;
  auditPageIndex = 0;
  auditPageSize = 20;
  readonly auditPageSizes = [20, 50, 100];
  auditForm = new FormGroup({
    action: new FormControl<string>('', { nonNullable: true }),
    username: new FormControl<string>('', { nonNullable: true }),
    from: new FormControl<string>('', { nonNullable: true }),
    to: new FormControl<string>('', { nonNullable: true }),
  });

  backups: BackupView[] = [];

  readonly pageSizes = [10, 20, 50];
  userQuery = '';
  userStatusFilter = 'TODOS';
  userRoleFilter: number | null = null;
  userPendingOnly = false;
  userPage = 1;
  userPageSize = 10;
  roleQuery = '';
  rolePage = 1;
  rolePageSize = 10;
  signerPage = 1;
  signerPageSize = 10;
  templatePage = 1;
  templatePageSize = 10;
  catalogItemQuery = '';
  catalogItemStatus: string | null = null;
  catalogPage = 1;
  catalogPageSize = 10;
  notificationQuery = '';
  notificationReadFilter: 'TODOS' | 'LEIDO' | 'PENDIENTE' = 'TODOS';
  notificationPage = 1;
  notificationPageSize = 10;
  backupStatusFilter: string | null = null;
  backupPage = 1;
  backupPageSize = 10;

  constructor(
    private readonly service: AdministrationService,
    private readonly destroyRef: DestroyRef,
  ) {
  }

  ngOnInit(): void {
    this.roleEditForm.controls.roleId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(roleId => {
        const role = this.roles.find(item => item.id === roleId);
        this.roleEditForm.controls.permissionIds.setValue(role ? role.permissions.map(p => p.id) : []);
      });
    this.refreshAll();
  }

  refreshAll(): void {
    this.clearFeedback();
    this.loadOverview();
    this.loadUsers();
    this.loadRoles();
    this.loadSigners();
    this.loadTemplates();
    this.loadCatalogs();
    this.loadParameters();
    this.loadNotifications();
    this.loadAudit(0);
    this.loadBackups();
  }

  loadOverview(): void {
    this.loading.overview = true;
    this.service.overview().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: overview => { this.overview = overview; this.loading.overview = false; },
      error: error => { this.loading.overview = false; this.fail(error); },
    });
  }

  // ---------------------------------------------------------------- Diálogos
  private rememberTrigger(event?: Event): void {
    const target = event?.currentTarget ?? event?.target;
    if (target instanceof HTMLElement) {
      this.lastDialogTrigger = target;
    }
  }

  restoreDialogFocus(): void {
    if (this.lastDialogTrigger?.isConnected) {
      this.lastDialogTrigger.focus();
    }
    this.lastDialogTrigger = undefined;
  }

  // ---------------------------------------------------------------- Mensajes
  private success(message: string): void {
    this.feedbackError = '';
    this.feedbackSuccess = message;
  }

  private fail(error: unknown): void {
    this.feedbackSuccess = '';
    this.feedbackError = this.errorMessage(error);
  }

  private errorMessage(error: unknown): string {
    const failure = error instanceof HttpErrorResponse ? error : null;
    const message = typeof failure?.error?.message === 'string' ? failure.error.message : '';
    return message || 'No se pudo completar la operación. Revisa los datos e inténtalo nuevamente.';
  }

  clearFeedback(): void {
    this.feedbackSuccess = '';
    this.feedbackError = '';
  }

  // ---------------------------------------------------------------- Usuarios y roles
  loadUsers(): void {
    this.loading.users = true;
    this.service.users().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: users => { this.users = users; this.loading.users = false; },
      error: error => { this.loading.users = false; this.fail(error); },
    });
  }

  loadRoles(): void {
    this.loading.roles = true;
    this.service.roles().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: roles => {
        this.roles = roles.map(role => ({ ...role, label: roleLabel(role.name) }));
        this.roleFilterOptions = [{ label: 'Todos los roles', id: null },
          ...this.roles.map(role => ({ label: role.label || role.name, id: role.id }))];
        this.loading.roles = false;
        if (this.roleToDelete) {
          const refreshed = this.roles.find(role => role.id === this.roleToDelete?.id);
          if (refreshed) {
            this.roleToDelete = refreshed;
          }
        }
      },
      error: error => { this.loading.roles = false; this.fail(error); },
    });
    this.service.permissions().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: permissions => this.permissions = [...permissions].sort((a, b) =>
        permissionOrder(a.code) - permissionOrder(b.code) || a.code.localeCompare(b.code)),
      error: error => this.fail(error),
    });
  }

  isPermissionSelected(permissionId: number): boolean {
    return (this.roleEditForm.controls.permissionIds.value ?? []).includes(permissionId);
  }

  togglePermission(permissionId: number, checked: boolean): void {
    const current = this.roleEditForm.controls.permissionIds.value ?? [];
    let next: number[];
    if (!checked) {
      next = current.filter(id => id !== permissionId);
    } else {
      next = current.includes(permissionId) ? current : [...current, permissionId];
    }
    this.roleEditForm.controls.permissionIds.setValue(next);
  }

  openPermissionInfo(permission: AdminPermission, event?: Event): void {
    this.rememberTrigger(event);
    this.selectedPermission = permission;
    this.permissionInfoVisible = true;
  }

  openNewUserDialog(event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.userForm.reset({ personId: null, username: '', password: '', mustChangePassword: true, roleIds: [] });
    this.showUserPassword = false;
    this.availablePersons = [];
    this.personSearch = '';
    this.userDialogVisible = true;
  }

  closeUserDialog(): void {
    if (this.userSaving) return;
    this.userDialogVisible = false;
  }

  openCreateRoleDialog(event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.roleDialogMode = 'create';
    this.newRoleForm.reset({ name: '', description: '' });
    this.roleDialogVisible = true;
  }

  openRolePermissionsDialog(role: AdminRole, event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.roleDialogMode = 'edit';
    this.roleEditForm.controls.roleId.setValue(role.id);
    this.roleDialogVisible = true;
  }

  closeRoleDialog(): void {
    if (this.roleSaving) return;
    this.roleDialogVisible = false;
  }

  permissionHelp(code: string): string {
    return permissionHelp(code);
  }

  permissionTitle(permission: AdminPermission): string {
    return permission.description || permission.code;
  }

  roleLabel(name: string): string {
    return roleLabel(name);
  }

  selectedRoleLabel(): string {
    const roleId = this.roleEditForm.controls.roleId.value;
    const role = this.roles.find(item => item.id === roleId);
    return role ? (role.label || role.name) : '';
  }

  searchPersons(): void {
    this.service.availablePersons(this.personSearch)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: persons => {
          this.availablePersons = persons;
          if (persons.length === 1) {
            this.userForm.controls.personId.setValue(persons[0].personId);
          }
          if (persons.length === 0) {
            this.feedbackError = 'No hay personas disponibles con ese criterio.';
          }
        },
        error: error => this.fail(error),
      });
  }

  createUser(): void {
    this.clearFeedback();
    this.userForm.markAllAsTouched();
    if (this.userForm.invalid) {
      this.feedbackError = 'Completa persona, usuario (minúsculas) y contraseña inicial válida.';
      return;
    }
    const values = this.userForm.getRawValue();
    this.userSaving = true;
    this.service.createUser({
      personId: values.personId as number,
      username: values.username.trim(),
      password: values.password,
      mustChangePassword: values.mustChangePassword,
      roleIds: values.roleIds ?? [],
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: user => {
        this.userSaving = false;
        this.userDialogVisible = false;
        this.showUserPassword = false;
        this.success(`Usuario ${user.username} creado correctamente.`);
        this.userForm.reset({ personId: null, username: '', password: '', mustChangePassword: true, roleIds: [] });
        this.availablePersons = [];
        this.personSearch = '';
        this.loadUsers();
        this.loadRoles();
      },
      error: error => { this.userSaving = false; this.fail(error); },
    });
  }

  isNewUserRoleSelected(roleId: number): boolean {
    return (this.userForm.controls.roleIds.value ?? []).includes(roleId);
  }

  toggleNewUserRole(roleId: number, checked: boolean): void {
    const current = this.userForm.controls.roleIds.value ?? [];
    this.userForm.controls.roleIds.setValue(checked
      ? [...new Set([...current, roleId])]
      : current.filter(id => id !== roleId));
  }

  selectedNewUserRoleCount(): number {
    return (this.userForm.controls.roleIds.value ?? []).length;
  }

  isUserRoleSelected(roleId: number): boolean {
    return (this.userRolesForm.controls.roleIds.value ?? []).includes(roleId);
  }

  toggleUserRole(roleId: number, checked: boolean): void {
    const current = this.userRolesForm.controls.roleIds.value ?? [];
    this.userRolesForm.controls.roleIds.setValue(checked
      ? [...new Set([...current, roleId])]
      : current.filter(id => id !== roleId));
  }

  selectedUserRoleCount(): number {
    return (this.userRolesForm.controls.roleIds.value ?? []).length;
  }

  openRolesDialog(user: AdminUser, event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.selectedUser = user;
    this.userRolesForm.controls.roleIds.setValue(user.roles.map(role => role.id));
    this.rolesDialogVisible = true;
  }

  saveUserRoles(): void {
    if (!this.selectedUser) {
      return;
    }
    this.service.updateUserRoles(this.selectedUser.id, this.userRolesForm.controls.roleIds.value ?? [])
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => {
          this.rolesDialogVisible = false;
          this.success('Roles del usuario actualizados.');
          this.loadUsers();
          this.loadRoles();
        },
        error: error => this.fail(error),
      });
  }

  toggleUserStatus(user: AdminUser): void {
    this.clearFeedback();
    const nextStatus = user.status === 'ACTIVO' ? 'INACTIVO' : 'ACTIVO';
    this.service.updateUserStatus(user.id, nextStatus).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.success(`Usuario ${user.username} marcado como ${nextStatus}.`);
        this.loadUsers();
      },
      error: error => this.fail(error),
    });
  }

  resetUserPassword(user: AdminUser): void {
    this.clearFeedback();
    this.service.resetPassword(user.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        const detail = result.temporaryPassword ? ` Contraseña temporal: ${result.temporaryPassword}` : '';
        this.success(`Contraseña restablecida para ${user.username}.${detail}`);
        this.loadUsers();
      },
      error: error => this.fail(error),
    });
  }

  createRole(): void {
    this.clearFeedback();
    this.newRoleForm.markAllAsTouched();
    if (this.newRoleForm.invalid) {
      this.feedbackError = 'Indica un nombre de rol (mayúsculas y guion bajo, 3 a 50 caracteres).';
      return;
    }
    const values = this.newRoleForm.getRawValue();
    this.roleSaving = true;
    this.service.createRole(values.name.trim().toUpperCase(), values.description.trim())
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: role => {
          this.roleSaving = false;
          this.roleDialogVisible = false;
          this.success(`Rol ${role.name} creado. Ya puedes asignarle permisos.`);
          this.newRoleForm.reset({ name: '', description: '' });
          this.loadRoles();
        },
        error: error => { this.roleSaving = false; this.fail(error); },
      });
  }

  canDeleteRole(role: AdminRole): boolean {
    return role.name !== 'SUPERADMIN' && role.assignedPersons === 0;
  }

  openDeleteRoleDialog(role: AdminRole, event?: Event): void {
    if (!this.canDeleteRole(role)) {
      return;
    }
    this.rememberTrigger(event);
    this.roleToDelete = role;
    this.roleDeleteError = '';
    this.roleDeleteLoading = false;
    this.roleDeleteDialogVisible = true;
  }

  cancelDeleteRole(): void {
    this.roleDeleteDialogVisible = false;
    this.roleToDelete = null;
    this.roleDeleteError = '';
    this.roleDeleteLoading = false;
  }

  confirmDeleteRole(): void {
    if (!this.roleToDelete || this.roleDeleteLoading) {
      return;
    }
    this.clearFeedback();
    this.roleDeleteError = '';
    this.roleDeleteLoading = true;
    const role = this.roleToDelete;
    this.service.deleteRole(role.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.roleDeleteLoading = false;
        this.roleDeleteDialogVisible = false;
        this.roleToDelete = null;
        if (this.roleEditForm.controls.roleId.value === role.id) {
          this.roleEditForm.controls.roleId.setValue(null);
        }
        this.success(`Rol ${role.label || role.name} eliminado.`);
        this.loadRoles();
      },
      error: error => {
        this.roleDeleteLoading = false;
        this.roleDeleteError = this.errorMessage(error);
        this.loadRoles();
      },
    });
  }

  saveRolePermissions(): void {
    this.clearFeedback();
    const roleId = this.roleEditForm.controls.roleId.value;
    if (!roleId) {
      this.feedbackError = 'Selecciona un rol para editar sus permisos.';
      return;
    }
    this.roleSaving = true;
    this.service.updateRolePermissions(roleId, this.roleEditForm.controls.permissionIds.value ?? [])
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: role => {
          this.roleSaving = false;
          this.roleDialogVisible = false;
          this.success(`Permisos del rol ${role.name} actualizados.`);
          this.loadRoles();
        },
        error: error => { this.roleSaving = false; this.fail(error); },
      });
  }

  // ---------------------------------------------------------------- Firmante
  loadSigners(): void {
    this.loading.signers = true;
    this.service.signers().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: signers => { this.signers = signers; this.loading.signers = false; },
      error: error => { this.loading.signers = false; this.fail(error); },
    });
  }

  openNewSignerDialog(event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.resetSignerForm();
    this.signerDialogVisible = true;
  }

  searchSignerPersons(): void {
    this.service.signerPersons(this.signerSearch).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: persons => {
        this.signerPersons = persons;
        if (persons.length === 1) {
          this.signerForm.controls.personId.setValue(persons[0].personId);
        }
      },
      error: error => this.fail(error),
    });
  }

  onSignerFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.length ? input.files[0] : null;
    if (!file) {
      return;
    }
    if (file.type !== 'image/png' && file.type !== 'image/jpeg') {
      this.feedbackError = 'La firma debe ser una imagen PNG o JPEG.';
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      this.feedbackError = 'La imagen de firma no puede superar 5 MB.';
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      this.signerFileName = `${file.name} (${Math.round(file.size / 1024)} KB)`;
      this.signerForm.controls.contentType.setValue(file.type);
      if (typeof reader.result === 'string') {
        this.signerForm.controls.imageBase64.setValue(reader.result);
      }
    };
    reader.onerror = () => this.feedbackError = 'No se pudo leer la imagen seleccionada.';
    reader.readAsDataURL(file);
  }

  onSignerP12FileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.length ? input.files[0] : null;
    if (!file) {
      return;
    }
    const name = file.name.toLowerCase();
    if (!name.endsWith('.p12') && !name.endsWith('.pfx')) {
      this.feedbackError = 'La firma electrónica debe ser un archivo .p12 o .pfx.';
      return;
    }
    if (file.size > 1024 * 1024) {
      this.feedbackError = 'El archivo .p12 no puede superar 1 MB.';
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        this.signerP12Base64 = reader.result;
        this.signerP12FileName = `${file.name} (${Math.round(file.size / 1024)} KB)`;
        this.signerRemoveP12 = false;
        this.feedbackError = '';
      }
    };
    reader.onerror = () => this.feedbackError = 'No se pudo leer el archivo .p12 seleccionado.';
    reader.readAsDataURL(file);
  }

  openSignerEdit(signer: SignerSummary, event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.editingSignerId = signer.id;
    this.signerDialogVisible = true;
    this.signerPersonMode = 'existing';
    this.signerPersons = [{ personId: signer.personId, identification: '', fullName: signer.personName }];
    this.signerSearch = '';
    this.signerFileName = '';
    this.signerP12FileName = '';
    this.signerP12Base64 = '';
    this.signerP12Password = '';
    this.signerRemoveP12 = false;
    this.showSignerP12Password = false;
    this.signerNewPersonForm.reset({
      identification: '', firstNames: '', lastNames: '', teacherId: '', email: '', department: '',
    });
    this.signerForm.controls.imageBase64.clearValidators();
    this.signerForm.controls.imageBase64.updateValueAndValidity();
    this.signerForm.reset({
      personId: signer.personId,
      position: signer.position,
      startDate: signer.startDate,
      contentType: '',
      imageBase64: '',
    });
  }

  cancelSignerEdit(): void {
    this.clearFeedback();
    this.resetSignerForm();
  }

  saveSigner(): void {
    if (this.editingSignerId === null) {
      this.createSigner();
    } else {
      this.updateSigner();
    }
  }

  createSigner(): void {
    this.clearFeedback();
    const values = this.signerForm.getRawValue();
    if (this.signerPersonMode === 'existing' && values.personId === null) {
      this.feedbackError = 'Selecciona persona, cargo, fecha de inicio y una imagen de firma.';
      return;
    }
    if (this.signerPersonMode === 'new' && this.signerNewPersonForm.invalid) {
      this.feedbackError = 'Completa cédula, nombres y apellidos de la nueva persona.';
      return;
    }
    if (values.position.trim().length < 3 || !values.startDate || !values.imageBase64) {
      this.feedbackError = 'Selecciona persona, cargo, fecha de inicio y una imagen de firma.';
      return;
    }
    if (this.hasP12WithoutPassword()) {
      this.feedbackError = 'Indica la contraseña del archivo .p12.';
      return;
    }
    this.signerSaving = true;
    this.service.createSigner({
      personId: this.signerPersonMode === 'existing' ? values.personId : null,
      newPerson: this.signerPersonMode === 'new' ? this.newPersonPayload() : null,
      position: values.position.trim(),
      startDate: values.startDate,
      contentType: values.contentType,
      imageBase64: values.imageBase64,
      electronicSignature: this.p12Payload(),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: signer => {
        this.signerSaving = false;
        this.success(`Firmante ${signer.personName} registrado como activo.`);
        this.resetSignerForm();
        this.loadSigners();
        this.loadOverview();
      },
      error: error => { this.signerSaving = false; this.fail(error); },
    });
  }

  updateSigner(): void {
    if (this.editingSignerId === null) {
      return;
    }
    this.clearFeedback();
    const values = this.signerForm.getRawValue();
    if (this.signerPersonMode === 'existing' && values.personId === null) {
      this.feedbackError = 'Selecciona la persona firmante o crea una nueva.';
      return;
    }
    if (this.signerPersonMode === 'new' && this.signerNewPersonForm.invalid) {
      this.feedbackError = 'Completa cédula, nombres y apellidos de la nueva persona.';
      return;
    }
    if (values.position.trim().length < 3 || !values.startDate) {
      this.feedbackError = 'Completa el cargo y la fecha de inicio de vigencia.';
      return;
    }
    if (this.hasP12WithoutPassword()) {
      this.feedbackError = 'Indica la contraseña del archivo .p12.';
      return;
    }
    this.signerSaving = true;
    this.service.updateSigner(this.editingSignerId, {
      personId: this.signerPersonMode === 'existing' ? values.personId : null,
      newPerson: this.signerPersonMode === 'new' ? this.newPersonPayload() : null,
      position: values.position.trim(),
      startDate: values.startDate,
      contentType: values.imageBase64 ? values.contentType : null,
      imageBase64: values.imageBase64 || null,
      electronicSignature: this.p12Payload(),
      removeElectronicSignature: this.signerRemoveP12 && !this.signerP12Base64,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: signer => {
        this.signerSaving = false;
        this.success(`Firmante ${signer.personName} actualizado.`);
        this.resetSignerForm();
        this.loadSigners();
        this.loadOverview();
      },
      error: error => { this.signerSaving = false; this.fail(error); },
    });
  }

  deactivateSigner(signer: SignerSummary): void {
    this.clearFeedback();
    this.service.deactivateSigner(signer.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.success('Vigencia del firmante finalizada.');
        this.loadSigners();
        this.loadOverview();
      },
      error: error => this.fail(error),
    });
  }

  currentEditingElectronicSignature(): SignerElectronicSignature | null {
    if (this.editingSignerId === null) {
      return null;
    }
    return this.signers.find(signer => signer.id === this.editingSignerId)?.electronicSignature ?? null;
  }

  private hasP12WithoutPassword(): boolean {
    return this.signerP12Base64.length > 0 && this.signerP12Password.length === 0;
  }

  private p12Payload(): SignerP12Upload | null {
    return this.signerP12Base64 ? { base64: this.signerP12Base64, password: this.signerP12Password } : null;
  }

  private newPersonPayload(): SignerNewPerson {
    const raw = this.signerNewPersonForm.getRawValue();
    return {
      identification: raw.identification.trim(),
      teacherId: raw.teacherId.trim() || null,
      firstNames: raw.firstNames.trim(),
      lastNames: raw.lastNames.trim(),
      email: raw.email.trim() || null,
      department: raw.department.trim() || null,
    };
  }

  private resetSignerForm(): void {
    this.signerDialogVisible = false;
    this.editingSignerId = null;
    this.signerPersonMode = 'existing';
    this.signerForm.controls.imageBase64.setValidators([Validators.required]);
    this.signerForm.reset({ personId: null, position: '', startDate: '', contentType: '', imageBase64: '' });
    this.signerForm.controls.imageBase64.updateValueAndValidity();
    this.signerNewPersonForm.reset({
      identification: '', firstNames: '', lastNames: '', teacherId: '', email: '', department: '',
    });
    this.signerPersons = [];
    this.signerSearch = '';
    this.signerFileName = '';
    this.signerP12FileName = '';
    this.signerP12Base64 = '';
    this.signerP12Password = '';
    this.signerRemoveP12 = false;
    this.showSignerP12Password = false;
  }

  // ---------------------------------------------------------------- Plantilla
  loadTemplates(): void {
    this.loading.templates = true;
    this.service.templates().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: templates => { this.templates = templates; this.loading.templates = false; },
      error: error => { this.loading.templates = false; this.fail(error); },
    });
  }

  openTemplate(template: TemplateSummary, event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.service.template(template.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (detail: TemplateDetail) => {
        this.selectedTemplateId = detail.id;
        this.templateCode = detail.code;
        this.templateName = detail.name;
        this.templateForm.setValue({ version: detail.version, content: detail.content });
        this.templateDialogVisible = true;
      },
      error: error => this.fail(error),
    });
  }

  closeTemplateDialog(): void {
    if (this.templateSaving) return;
    this.templateDialogVisible = false;
  }

  saveTemplate(): void {
    this.clearFeedback();
    if (this.selectedTemplateId === null) {
      return;
    }
    this.templateForm.markAllAsTouched();
    if (this.templateForm.invalid) {
      this.feedbackError = 'La versión y el contenido HTML son obligatorios.';
      return;
    }
    const values = this.templateForm.getRawValue();
    this.templateSaving = true;
    this.service.updateTemplate(this.selectedTemplateId, values.version.trim(), values.content)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: detail => {
          this.templateSaving = false;
          this.templateDialogVisible = false;
          this.success(`Plantilla ${detail.code} actualizada a la versión ${detail.version}.`);
          this.loadTemplates();
        },
        error: error => { this.templateSaving = false; this.fail(error); },
      });
  }

  // ---------------------------------------------------------------- Catalogos
  loadCatalogs(): void {
    this.loading.catalogs = true;
    this.service.catalogs().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: catalogs => {
        this.catalogs = catalogs;
        this.loading.catalogs = false;
        if (!this.selectedCatalogCode && catalogs.length) {
          this.selectCatalog(catalogs[0].code);
        } else if (this.selectedCatalogCode) {
          this.selectedCatalog = catalogs.find(catalog => catalog.code === this.selectedCatalogCode) ?? null;
        }
      },
      error: error => { this.loading.catalogs = false; this.fail(error); },
    });
  }

  openNewCatalogItemDialog(event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.editingItemId = null;
    this.catalogForm.controls.code.enable();
    this.catalogForm.reset({ code: '', value: '', order: 0, status: 'ACTIVO' });
    this.catalogItemDialogVisible = true;
  }

  openCsvDialog(event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.csvDialogVisible = true;
  }

  closeCsvDialog(): void {
    if (this.importSaving) return;
    this.csvDialogVisible = false;
  }

  selectCatalog(code: string): void {
    this.selectedCatalogCode = code;
    this.selectedCatalog = this.catalogs.find(catalog => catalog.code === code) ?? null;
    this.editingItemId = null;
    this.catalogItemQuery = '';
    this.catalogItemStatus = null;
    this.catalogPage = 1;
    this.catalogForm.reset({ code: '', value: '', order: 0, status: 'ACTIVO' });
  }

  editCatalogItem(item: CatalogItem, event?: Event): void {
    this.clearFeedback();
    this.rememberTrigger(event);
    this.editingItemId = item.id;
    this.catalogForm.setValue({ code: item.code, value: item.value, order: item.order, status: item.status });
    this.catalogForm.controls.code.disable();
    this.catalogItemDialogVisible = true;
  }

  cancelItemEdit(): void {
    this.catalogItemDialogVisible = false;
    this.editingItemId = null;
    this.catalogForm.controls.code.enable();
    this.catalogForm.reset({ code: '', value: '', order: 0, status: 'ACTIVO' });
  }

  saveCatalogItem(): void {
    this.clearFeedback();
    if (!this.selectedCatalog) {
      return;
    }
    this.catalogForm.markAllAsTouched();
    if (this.catalogForm.invalid) {
      this.feedbackError = 'Completa código, valor y orden del ítem.';
      return;
    }
    const values = this.catalogForm.getRawValue();
    const editing = this.editingItemId !== null;
    const request$ = editing
      ? this.service.updateCatalogItem(this.selectedCatalog.code, this.editingItemId!,
        { value: values.value.trim(), order: values.order, status: values.status })
      : this.service.upsertCatalogItem(this.selectedCatalog.code,
        { code: values.code.trim().toUpperCase(), value: values.value.trim(), order: values.order });
    this.catalogSaving = true;
    request$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: catalog => {
        this.catalogSaving = false;
        this.success(editing ? 'Ítem actualizado.' : 'Ítem registrado.');
        this.cancelItemEdit();
        this.selectedCatalog = catalog;
        this.loadCatalogs();
      },
      error: error => { this.catalogSaving = false; this.fail(error); },
    });
  }

  importCatalog(): void {
    this.clearFeedback();
    if (!this.selectedCatalog) {
      return;
    }
    this.importForm.markAllAsTouched();
    if (this.importForm.invalid) {
      this.feedbackError = 'Pega el contenido CSV a importar.';
      return;
    }
    this.importSaving = true;
    this.service.importCatalogCsv(this.selectedCatalog.code, this.importForm.controls.csv.value)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: result => {
          this.importSaving = false;
          this.csvDialogVisible = false;
          this.success(`Importación completada: ${result.inserted} insertados, ${result.updated} actualizados.`);
          this.importForm.reset({ csv: '' });
          this.loadCatalogs();
        },
        error: error => { this.importSaving = false; this.fail(error); },
      });
  }

  // ---------------------------------------------------------------- Parametros
  loadParameters(): void {
    this.loading.parameters = true;
    this.service.parameters().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: parameters => {
        this.parameters = parameters;
        this.parameterEdits = {};
        parameters.forEach(parameter => this.parameterEdits[parameter.key] = parameter.value);
        this.parameterGroups = this.buildParameterGroups(parameters);
        this.loading.parameters = false;
      },
      error: error => { this.loading.parameters = false; this.fail(error); },
    });
  }

  hasParameterChanges(): boolean {
    return this.dirtyParameters().length > 0;
  }

  dirtyParameterCount(): number {
    return this.dirtyParameters().length;
  }

  discardParameterChanges(): void {
    this.clearFeedback();
    this.parameters.forEach(parameter => this.parameterEdits[parameter.key] = parameter.value);
  }

  saveParameters(): void {
    this.clearFeedback();
    const changed = this.dirtyParameters();
    if (!changed.length || this.savingParameters) {
      return;
    }
    this.savingParameters = true;
    forkJoin(changed.map(parameter =>
      this.service.updateParameter(parameter.key, (this.parameterEdits[parameter.key] ?? parameter.value).trim()))).pipe(
      takeUntilDestroyed(this.destroyRef),
    ).subscribe({
      next: updated => {
        this.savingParameters = false;
        this.success(`Configuración actualizada (${updated.length} parámetro(s)).`);
        this.loadParameters();
        this.loadOverview();
      },
      error: error => {
        this.savingParameters = false;
        this.fail(error);
        // Algunos PUT pudieron persistirse antes del error: sincroniza la vista con el servidor.
        this.loadParameters();
      },
    });
  }

  private dirtyParameters(): SystemParameter[] {
    return this.parameters.filter(parameter =>
      (this.parameterEdits[parameter.key] ?? parameter.value) !== parameter.value);
  }

  private buildParameterGroups(parameters: SystemParameter[]): ParameterGroupView[] {
    const byKey = new Map(parameters.map(parameter => [parameter.key, parameter]));
    const used = new Set<string>();
    const groups: ParameterGroupView[] = [];
    for (const definition of PARAMETER_GROUPS) {
      const items: ParameterItemView[] = [];
      for (const code of definition.codes) {
        const parameter = byKey.get(code);
        if (parameter) {
          used.add(code);
          items.push(this.parameterView(parameter));
        }
      }
      if (items.length) {
        groups.push({ key: definition.key, title: definition.title,
          description: definition.description, items });
      }
    }
    const remaining = parameters.filter(parameter => !used.has(parameter.key)).map(p => this.parameterView(p));
    if (remaining.length) {
      groups.push({ key: 'other', title: 'Otros parámetros',
        description: 'Parámetros adicionales registrados en el sistema.', items: remaining });
    }
    return groups;
  }

  private parameterView(parameter: SystemParameter): ParameterItemView {
    return { ...parameter, label: parameterLabel(parameter.key), help: parameterHelp(parameter.key) };
  }

  onParameterInput(key: string, event: Event): void {
    this.parameterEdits[key] = (event.target as HTMLInputElement).value;
  }

  onParameterBooleanChange(key: string, value: string): void {
    this.parameterEdits[key] = value;
  }

  // ---------------------------------------------------------------- Notificaciones
  loadNotifications(): void {
    this.loading.notifications = true;
    this.service.notifications().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: overview => { this.notifications = overview; this.loading.notifications = false; },
      error: error => { this.loading.notifications = false; this.fail(error); },
    });
  }

  // ---------------------------------------------------------------- Auditoria
  loadAudit(page: number): void {
    const filters = this.auditForm.getRawValue();
    this.loading.audit = true;
    this.service.audit(page, this.auditPageSize, filters.action, filters.username, filters.from, filters.to)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: audit => {
          this.auditPage = audit;
          this.auditPageIndex = audit.page;
          this.loading.audit = false;
        },
        error: error => { this.loading.audit = false; this.fail(error); },
      });
  }

  searchAudit(): void {
    this.loadAudit(0);
  }

  auditPrevious(): void {
    if (this.auditPageIndex > 0) {
      this.loadAudit(this.auditPageIndex - 1);
    }
  }

  auditNext(): void {
    if (this.auditPage && this.auditPageIndex + 1 < this.auditPage.totalPages) {
      this.loadAudit(this.auditPageIndex + 1);
    }
  }

  onAuditPageSize(event: Event): void {
    const size = Number((event.target as HTMLSelectElement).value);
    if (this.auditPageSizes.includes(size)) this.auditPageSize = size;
    this.loadAudit(0);
  }

  clearAuditFilters(): void {
    this.auditForm.reset({ action: '', username: '', from: '', to: '' });
    this.loadAudit(0);
  }

  // ---------------------------------------------------------------- Respaldos
  loadBackups(): void {
    this.loading.backups = true;
    this.service.backups().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: backups => { this.backups = backups; this.loading.backups = false; },
      error: error => { this.loading.backups = false; this.fail(error); },
    });
  }

  generateBackup(): void {
    this.clearFeedback();
    this.backupGenerating = true;
    this.service.generateBackup().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: backup => {
        this.backupGenerating = false;
        this.success(`Respaldo generado: ${backup.fileName} (${this.formatBytes(backup.sizeBytes)}).`);
        this.loadBackups();
      },
      error: error => { this.backupGenerating = false; this.fail(error); },
    });
  }

  downloadBackup(backup: BackupView): void {
    this.clearFeedback();
    this.service.downloadBackup(backup.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = backup.fileName;
        anchor.click();
        URL.revokeObjectURL(url);
      },
      error: error => this.fail(error),
    });
  }

  // ---------------------------------------------------------------- Filtros y paginacion
  private pageSlice<T>(items: T[], page: number, size: number): T[] {
    const start = (page - 1) * size;
    return items.slice(start, start + size);
  }

  private pageCount(total: number, size: number): number {
    return Math.max(1, Math.ceil(total / size));
  }

  get filteredUsers(): AdminUser[] {
    const query = this.userQuery.trim().toLowerCase();
    return this.users.filter(user => {
      const matchesQuery = !query || [user.username, user.personName, user.identification, user.email ?? '']
        .some(value => value.toLowerCase().includes(query));
      const matchesStatus = this.userStatusFilter === 'TODOS' || user.status === this.userStatusFilter;
      const matchesRole = this.userRoleFilter === null || user.roles.some(role => role.id === this.userRoleFilter);
      const matchesPending = !this.userPendingOnly || user.mustChangePassword;
      return matchesQuery && matchesStatus && matchesRole && matchesPending;
    });
  }
  get pagedUsers(): AdminUser[] { return this.pageSlice(this.filteredUsers, this.userPage, this.userPageSize); }
  get usersPageCount(): number { return this.pageCount(this.filteredUsers.length, this.userPageSize); }
  onUsersPage(event: { page?: number; rows?: number }): void {
    if (event.rows && this.pageSizes.includes(event.rows)) this.userPageSize = event.rows;
    this.userPage = (event.page ?? 0) + 1;
  }
  resetUsersPage(): void { this.userPage = 1; }

  get filteredRoles(): AdminRole[] {
    const query = this.roleQuery.trim().toLowerCase();
    return this.roles.filter(role => !query || role.name.toLowerCase().includes(query)
      || (role.label ?? '').toLowerCase().includes(query) || (role.description ?? '').toLowerCase().includes(query));
  }
  get pagedRoles(): AdminRole[] { return this.pageSlice(this.filteredRoles, this.rolePage, this.rolePageSize); }
  get rolesPageCount(): number { return this.pageCount(this.filteredRoles.length, this.rolePageSize); }
  onRolesPage(event: { page?: number; rows?: number }): void {
    if (event.rows && this.pageSizes.includes(event.rows)) this.rolePageSize = event.rows;
    this.rolePage = (event.page ?? 0) + 1;
  }

  get pagedSigners(): SignerSummary[] { return this.pageSlice(this.signers, this.signerPage, this.signerPageSize); }
  get signersPageCount(): number { return this.pageCount(this.signers.length, this.signerPageSize); }
  onSignersPage(event: { page?: number; rows?: number }): void {
    if (event.rows && this.pageSizes.includes(event.rows)) this.signerPageSize = event.rows;
    this.signerPage = (event.page ?? 0) + 1;
  }

  get pagedTemplates(): TemplateSummary[] { return this.pageSlice(this.templates, this.templatePage, this.templatePageSize); }
  get templatesPageCount(): number { return this.pageCount(this.templates.length, this.templatePageSize); }
  onTemplatesPage(event: { page?: number; rows?: number }): void {
    if (event.rows && this.pageSizes.includes(event.rows)) this.templatePageSize = event.rows;
    this.templatePage = (event.page ?? 0) + 1;
  }

  get filteredCatalogItems(): CatalogItem[] {
    const query = this.catalogItemQuery.trim().toLowerCase();
    return (this.selectedCatalog?.items ?? []).filter(item =>
      (!query || item.code.toLowerCase().includes(query) || item.value.toLowerCase().includes(query))
      && (this.catalogItemStatus === null || item.status === this.catalogItemStatus));
  }
  get pagedCatalogItems(): CatalogItem[] {
    return this.pageSlice(this.filteredCatalogItems, this.catalogPage, this.catalogPageSize);
  }
  get catalogItemsPageCount(): number {
    return this.pageCount(this.filteredCatalogItems.length, this.catalogPageSize);
  }
  onCatalogPage(event: { page?: number; rows?: number }): void {
    if (event.rows && this.pageSizes.includes(event.rows)) this.catalogPageSize = event.rows;
    this.catalogPage = (event.page ?? 0) + 1;
  }
  resetCatalogPage(): void { this.catalogPage = 1; }

  get filteredNotices(): { requestId: number; caseId: number; applicantName: string; analystName: string;
    identifier: string; confirmedAt: string; readByAnalyst: boolean }[] {
    const notices = this.notifications?.notices ?? [];
    const query = this.notificationQuery.trim().toLowerCase();
    return notices.filter(notice => {
      const matchesRead = this.notificationReadFilter === 'TODOS'
        || (this.notificationReadFilter === 'LEIDO' && notice.readByAnalyst)
        || (this.notificationReadFilter === 'PENDIENTE' && !notice.readByAnalyst);
      const matchesQuery = !query || [notice.applicantName, notice.analystName ?? '', notice.identifier,
        String(notice.requestId), String(notice.caseId)].some(value => value.toLowerCase().includes(query));
      return matchesRead && matchesQuery;
    });
  }
  get pagedNotices() {
    return this.pageSlice(this.filteredNotices, this.notificationPage, this.notificationPageSize);
  }
  get noticesPageCount(): number {
    return this.pageCount(this.filteredNotices.length, this.notificationPageSize);
  }
  onNoticesPage(event: { page?: number; rows?: number }): void {
    if (event.rows && this.pageSizes.includes(event.rows)) this.notificationPageSize = event.rows;
    this.notificationPage = (event.page ?? 0) + 1;
  }
  resetNoticesPage(): void { this.notificationPage = 1; }

  get filteredBackups(): BackupView[] {
    return this.backups.filter(backup => this.backupStatusFilter === null || backup.status === this.backupStatusFilter);
  }
  get pagedBackups(): BackupView[] {
    return this.pageSlice(this.filteredBackups, this.backupPage, this.backupPageSize);
  }
  get backupsPageCount(): number {
    return this.pageCount(this.filteredBackups.length, this.backupPageSize);
  }
  onBackupsPage(event: { page?: number; rows?: number }): void {
    if (event.rows && this.pageSizes.includes(event.rows)) this.backupPageSize = event.rows;
    this.backupPage = (event.page ?? 0) + 1;
  }
  resetBackupsPage(): void { this.backupPage = 1; }

  // ---------------------------------------------------------------- Utilidades
  roleNames(user: AdminUser): string {
    return user.roles.length ? user.roles.map(role => roleLabel(role.name)).join(', ') : 'Sin roles';
  }

  formatDate(value: string | null | undefined): string {
    return value ? value.replace('T', ' ').slice(0, 16) : '—';
  }

  formatBytes(bytes: number): string {
    if (bytes < 1024) {
      return `${bytes} B`;
    }
    if (bytes < 1024 * 1024) {
      return `${(bytes / 1024).toFixed(1)} KB`;
    }
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  }
}
