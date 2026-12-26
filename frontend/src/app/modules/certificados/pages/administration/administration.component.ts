/**
 * Archivo: administration.component.ts. Modulo: certificados.
 * Panel de administracion: usuarios/roles, firmante, plantilla, catalogos, parametros, notificaciones, auditoria y respaldo.
 */
import { Component, DestroyRef, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { AdministrationService } from '../../services/administration.service';
import {
  AdminPermission, AdminRole, AdminUser, AuditPage, AvailablePerson, BackupView, Catalog, CatalogItem,
  SignerPerson, SignerSummary, SystemOverview, SystemParameter, TemplateDetail, TemplateSummary,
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
  overview: SystemOverview | null = null;
  readonly booleanOptions = [
    { label: 'Activado', value: 'true' },
    { label: 'Desactivado', value: 'false' },
  ];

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
  readonly auditPageSize = 20;
  auditForm = new FormGroup({
    action: new FormControl<string>('', { nonNullable: true }),
    username: new FormControl<string>('', { nonNullable: true }),
    from: new FormControl<string>('', { nonNullable: true }),
    to: new FormControl<string>('', { nonNullable: true }),
  });

  backups: BackupView[] = [];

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
    this.service.overview().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: overview => this.overview = overview,
      error: error => this.fail(error),
    });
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
    this.service.users().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: users => this.users = users,
      error: error => this.fail(error),
    });
  }

  loadRoles(): void {
    this.service.roles().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: roles => {
        this.roles = roles.map(role => ({ ...role, label: roleLabel(role.name) }));
        if (this.roleToDelete) {
          const refreshed = this.roles.find(role => role.id === this.roleToDelete?.id);
          if (refreshed) {
            this.roleToDelete = refreshed;
          }
        }
      },
      error: error => this.fail(error),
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

  openPermissionInfo(permission: AdminPermission): void {
    this.selectedPermission = permission;
    this.permissionInfoVisible = true;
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
    this.service.createUser({
      personId: values.personId as number,
      username: values.username.trim(),
      password: values.password,
      mustChangePassword: values.mustChangePassword,
      roleIds: values.roleIds ?? [],
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: user => {
        this.success(`Usuario ${user.username} creado correctamente.`);
        this.userForm.reset({ personId: null, username: '', password: '', mustChangePassword: true, roleIds: [] });
        this.availablePersons = [];
        this.personSearch = '';
        this.loadUsers();
        this.loadRoles();
      },
      error: error => this.fail(error),
    });
  }

  openRolesDialog(user: AdminUser): void {
    this.clearFeedback();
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
    this.service.createRole(values.name.trim().toUpperCase(), values.description.trim())
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: role => {
          this.success(`Rol ${role.name} creado. Ya puedes asignarle permisos.`);
          this.newRoleForm.reset({ name: '', description: '' });
          this.loadRoles();
          this.roleEditForm.controls.roleId.setValue(role.id);
        },
        error: error => this.fail(error),
      });
  }

  canDeleteRole(role: AdminRole): boolean {
    return role.name !== 'SUPERADMIN' && role.assignedPersons === 0;
  }

  openDeleteRoleDialog(role: AdminRole): void {
    if (!this.canDeleteRole(role)) {
      return;
    }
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
    this.service.updateRolePermissions(roleId, this.roleEditForm.controls.permissionIds.value ?? [])
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: role => {
          this.success(`Permisos del rol ${role.name} actualizados.`);
          this.loadRoles();
        },
        error: error => this.fail(error),
      });
  }

  // ---------------------------------------------------------------- Firmante
  loadSigners(): void {
    this.service.signers().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: signers => this.signers = signers,
      error: error => this.fail(error),
    });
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

  createSigner(): void {
    this.clearFeedback();
    this.signerForm.markAllAsTouched();
    if (this.signerForm.invalid) {
      this.feedbackError = 'Selecciona persona, cargo, fecha de inicio y una imagen de firma.';
      return;
    }
    const values = this.signerForm.getRawValue();
    this.service.createSigner({
      personId: values.personId as number,
      position: values.position.trim(),
      startDate: values.startDate,
      contentType: values.contentType,
      imageBase64: values.imageBase64,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: signer => {
        this.success(`Firmante ${signer.personName} registrado como activo.`);
        this.signerForm.reset({ personId: null, position: '', startDate: '', contentType: '', imageBase64: '' });
        this.signerPersons = [];
        this.signerFileName = '';
        this.loadSigners();
      },
      error: error => this.fail(error),
    });
  }

  deactivateSigner(signer: SignerSummary): void {
    this.clearFeedback();
    this.service.deactivateSigner(signer.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.success('Vigencia del firmante finalizada.');
        this.loadSigners();
      },
      error: error => this.fail(error),
    });
  }

  // ---------------------------------------------------------------- Plantilla
  loadTemplates(): void {
    this.service.templates().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: templates => {
        this.templates = templates;
        const active = templates.find(template => template.status === 'ACTIVA') ?? templates[0];
        if (active && this.selectedTemplateId === null) {
          this.openTemplate(active);
        }
      },
      error: error => this.fail(error),
    });
  }

  openTemplate(template: TemplateSummary): void {
    this.clearFeedback();
    this.service.template(template.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (detail: TemplateDetail) => {
        this.selectedTemplateId = detail.id;
        this.templateCode = detail.code;
        this.templateName = detail.name;
        this.templateForm.setValue({ version: detail.version, content: detail.content });
      },
      error: error => this.fail(error),
    });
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
    this.service.updateTemplate(this.selectedTemplateId, values.version.trim(), values.content)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: detail => {
          this.success(`Plantilla ${detail.code} actualizada a la versión ${detail.version}.`);
          this.loadTemplates();
        },
        error: error => this.fail(error),
      });
  }

  // ---------------------------------------------------------------- Catalogos
  loadCatalogs(): void {
    this.service.catalogs().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: catalogs => {
        this.catalogs = catalogs;
        if (!this.selectedCatalogCode && catalogs.length) {
          this.selectCatalog(catalogs[0].code);
        } else if (this.selectedCatalogCode) {
          this.selectedCatalog = catalogs.find(catalog => catalog.code === this.selectedCatalogCode) ?? null;
        }
      },
      error: error => this.fail(error),
    });
  }

  selectCatalog(code: string): void {
    this.selectedCatalogCode = code;
    this.selectedCatalog = this.catalogs.find(catalog => catalog.code === code) ?? null;
    this.editingItemId = null;
    this.catalogForm.reset({ code: '', value: '', order: 0, status: 'ACTIVO' });
  }

  editCatalogItem(item: CatalogItem): void {
    this.editingItemId = item.id;
    this.catalogForm.setValue({ code: item.code, value: item.value, order: item.order, status: item.status });
    this.catalogForm.controls.code.disable();
  }

  cancelItemEdit(): void {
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
    const request$ = this.editingItemId !== null
      ? this.service.updateCatalogItem(this.selectedCatalog.code, this.editingItemId,
        { value: values.value.trim(), order: values.order, status: values.status })
      : this.service.upsertCatalogItem(this.selectedCatalog.code,
        { code: values.code.trim().toUpperCase(), value: values.value.trim(), order: values.order });
    request$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: catalog => {
        this.success(this.editingItemId !== null ? 'Ítem actualizado.' : 'Ítem registrado.');
        this.cancelItemEdit();
        this.selectedCatalog = catalog;
        this.loadCatalogs();
      },
      error: error => this.fail(error),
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
    this.service.importCatalogCsv(this.selectedCatalog.code, this.importForm.controls.csv.value)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: result => {
          this.success(`Importación completada: ${result.inserted} insertados, ${result.updated} actualizados.`);
          this.importForm.reset({ csv: '' });
          this.loadCatalogs();
        },
        error: error => this.fail(error),
      });
  }

  // ---------------------------------------------------------------- Parametros
  loadParameters(): void {
    this.service.parameters().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: parameters => {
        this.parameters = parameters;
        this.parameterEdits = {};
        parameters.forEach(parameter => this.parameterEdits[parameter.key] = parameter.value);
        this.parameterGroups = this.buildParameterGroups(parameters);
      },
      error: error => this.fail(error),
    });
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

  saveParameter(parameter: SystemParameter): void {
    this.clearFeedback();
    const value = this.parameterEdits[parameter.key] ?? '';
    this.service.updateParameter(parameter.key, value).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: updated => {
        this.success(`Configuración «${parameterLabel(updated.key)}» actualizada.`);
        this.loadParameters();
        this.loadOverview();
      },
      error: error => this.fail(error),
    });
  }

  // ---------------------------------------------------------------- Notificaciones
  loadNotifications(): void {
    this.service.notifications().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: overview => this.notifications = overview,
      error: error => this.fail(error),
    });
  }

  // ---------------------------------------------------------------- Auditoria
  loadAudit(page: number): void {
    const filters = this.auditForm.getRawValue();
    this.service.audit(page, this.auditPageSize, filters.action, filters.username, filters.from, filters.to)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: audit => {
          this.auditPage = audit;
          this.auditPageIndex = audit.page;
        },
        error: error => this.fail(error),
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

  // ---------------------------------------------------------------- Respaldos
  loadBackups(): void {
    this.service.backups().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: backups => this.backups = backups,
      error: error => this.fail(error),
    });
  }

  generateBackup(): void {
    this.clearFeedback();
    this.service.generateBackup().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: backup => {
        this.success(`Respaldo generado: ${backup.fileName} (${this.formatBytes(backup.sizeBytes)}).`);
        this.loadBackups();
      },
      error: error => this.fail(error),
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
