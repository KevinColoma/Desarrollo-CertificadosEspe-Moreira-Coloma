/**
 * Archivo: administration.interface.ts. Modulo: certificados.
 * Contratos del panel de administracion (usuarios, roles, firmante, plantilla, catalogos, parametros, auditoria y respaldos).
 */
export interface AdminRoleRef {
  id: number;
  name: string;
}

export interface AdminUser {
  id: number;
  personId: number;
  personName: string;
  identification: string;
  email: string | null;
  username: string;
  status: string;
  mustChangePassword: boolean;
  failedAttempts: number;
  lockedUntil: string | null;
  lastAccess: string | null;
  roles: AdminRoleRef[];
}

export interface AvailablePerson {
  personId: number;
  identification: string;
  fullName: string;
  email: string | null;
}

export interface CreateUserRequest {
  personId: number;
  username: string;
  password: string;
  mustChangePassword: boolean;
  roleIds: number[];
}

export interface AdminPermission {
  id: number;
  code: string;
  description: string;
  status: string;
}

export interface AdminRole {
  id: number;
  name: string;
  label?: string;
  description: string;
  permissions: AdminPermission[];
  assignedPersons: number;
}

export interface ResetPasswordResult {
  username: string;
  temporaryPassword: string | null;
}

export interface SignerElectronicSignature {
  alias: string;
  holder: string;
  issuer: string;
  serial: string;
  fingerprint: string;
  validFrom: string;
  validTo: string;
  registeredAt: string | null;
}

export interface SignerSummary {
  id: number;
  personId: number;
  personName: string;
  position: string;
  startDate: string;
  endDate: string | null;
  status: string;
  contentType: string;
  imageBytes: number;
  registeredAt: string;
  electronicSignature: SignerElectronicSignature | null;
}

export interface SignerPerson {
  personId: number;
  identification: string;
  fullName: string;
}

export interface SignerNewPerson {
  identification: string;
  teacherId: string | null;
  firstNames: string;
  lastNames: string;
  email: string | null;
  department: string | null;
}

export interface SignerP12Upload {
  base64: string;
  password: string;
}

export interface SignerCreateRequest {
  personId: number | null;
  newPerson: SignerNewPerson | null;
  position: string;
  startDate: string;
  contentType: string;
  imageBase64: string;
  electronicSignature: SignerP12Upload | null;
}

export interface SignerUpdateRequest {
  personId: number | null;
  newPerson: SignerNewPerson | null;
  position: string;
  startDate: string;
  contentType: string | null;
  imageBase64: string | null;
  electronicSignature: SignerP12Upload | null;
  removeElectronicSignature: boolean;
}

export interface TemplateSummary {
  id: number;
  code: string;
  name: string;
  version: string;
  status: string;
  registeredAt: string;
  updatedAt: string | null;
  updatedBy: string | null;
  contentLength: number;
}

export interface TemplateDetail {
  id: number;
  code: string;
  name: string;
  version: string;
  status: string;
  registeredAt: string;
  updatedAt: string | null;
  updatedBy: string | null;
  content: string;
}

export interface CatalogItem {
  id: number;
  code: string;
  value: string;
  order: number;
  status: string;
}

export interface Catalog {
  id: number;
  code: string;
  name: string;
  description: string;
  items: CatalogItem[];
}

export interface CatalogImportResult {
  inserted: number;
  updated: number;
  total: number;
}

export interface SystemParameter {
  key: string;
  value: string;
  description: string;
  type: string;
  updatedAt: string;
  updatedBy: string | null;
}

export interface AdminNotice {
  requestId: number;
  caseId: number;
  applicantName: string;
  analystName: string;
  identifier: string;
  confirmedAt: string;
  readByAnalyst: boolean;
}

export interface AdminNotificationsOverview {
  totalSigned: number;
  unreadNotices: number;
  pendingSignatures: number;
  notices: AdminNotice[];
}

export interface AuditEntry {
  id: number;
  date: string;
  username: string | null;
  personId: number | null;
  action: string;
  entity: string | null;
  entityId: string | null;
  detail: string | null;
  ip: string | null;
}

export interface AuditPage {
  items: AuditEntry[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface BackupView {
  id: number;
  fileName: string;
  sizeBytes: number;
  generatedAt: string;
  username: string | null;
  status: string;
  observation: string | null;
}

export interface SystemOverviewInfo {
  schemaName: string;
  database: string;
  serverTime: string;
  timeZone: string;
  dateFormat: string;
  sessionTimeout: string;
  activeTemplateCode: string;
  activeTemplateVersion: string;
  signerName: string;
  signerPosition: string;
  signerStartDate: string | null;
}

export interface SystemCounters {
  totalUsers: number;
  activeUsers: number;
  inactiveUsers: number;
  blockedUsers: number;
  pendingPasswordChange: number;
  totalRoles: number;
  totalPermissions: number;
  totalPersons: number;
  totalProjects: number;
  totalActivities: number;
  totalParticipations: number;
  totalRequests: number;
  internalRequests: number;
  externalRequests: number;
  issuedCertificates: number;
  pendingSignatures: number;
  openCases: number;
  closedCases: number;
  totalCatalogItems: number;
  totalBackups: number;
  auditEvents: number;
  auditEventsToday: number;
  totalGroupedCertificates: number;
}

export interface SystemOverview {
  system: SystemOverviewInfo;
  counters: SystemCounters;
}
