/**
 * Archivo: permission-catalog.ts. Modulo: certificados.
 * Textos en español y ayuda detallada de los permisos y roles del modulo para el panel de administracion.
 */

export const ROLE_HELP: Record<string, string> = {
  SUPERADMIN: 'Superadministrador',
  ADMINISTRADOR: 'Administrador',
  DOCENTE: 'Docente',
  ANALISTA: 'Analista',
  DIRECTOR_INVESTIGACION: 'Director de Investigación',
  RECEPCION: 'Analista',
};

export const PERMISSION_HELP: Record<string, string> = {
  VIEW_OWN_CONTEXT:
    'Permite iniciar sesión y consultar los datos básicos de la cuenta (/private/me). Lo tienen todos los roles activos.',
  VIEW_OWN_PARTICIPATIONS:
    'Habilita «Mi portafolio»: listado y detalle de las participaciones de investigación propias, con filtros, orden y paginación.',
  VIEW_OWN_INTERNAL_REQUESTS:
    'Permite ver las solicitudes internas propias y el seguimiento de sus certificados, incluida la descarga de la vista previa técnica en PDF.',
  CREATE_OWN_INTERNAL_REQUEST:
    'Permite registrar una solicitud de certificado para una participación propia. Si la participación es válida, el sistema emite el certificado en la misma operación.',
  GENERATE_OWN_GROUPED_CERTIFICATE:
    'Habilita la selección de varias participaciones propias para generar un certificado agrupado en PDF (vista previa y descarga firmada).',
  REGISTER_EXTERNAL_CASE:
    'Permite registrar en la pantalla Analista un caso externo (solicitante, correo y participaciones). El caso queda en estado RECIBIDO para su asignación.',
  VIEW_EXTERNAL_CASES:
    'Permite consultar todos los casos externos, su detalle y el estado de sus solicitudes, sin limitarse a los casos asignados.',
  VIEW_ASSIGNED_EXTERNAL_CASES:
    'Permite consultar únicamente los casos externos asignados al usuario, junto con sus solicitudes y el estado de atención.',
  ASSIGN_EXTERNAL_CASE:
    'Permite listar los analistas habilitados y asignar un caso externo en estado RECIBIDO a un analista; el caso pasa a ASIGNADO.',
  START_ASSIGNED_EXTERNAL_CASE:
    'Permite al analista iniciar la atención de un caso asignado; el caso pasa a EN_REVISION para poder revisar sus solicitudes.',
  REVIEW_ASSIGNED_EXTERNAL_REQUEST:
    'Permite aprobar (EMITIR), observar (OBSERVAR) o negar (NO_EMITIR) una solicitud externa asignada, registrando la revisión y su motivo.',
  DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE:
    'Permite descargar el certificado PDF y su vista previa de las solicitudes externas emitidas en casos asignados al analista.',
  REGISTER_EXTERNAL_CLARIFICATION:
    'Permite registrar una aclaración (referencia y resumen) sobre una solicitud observada y reabrirla a EN_REVISION para una segunda revisión.',
  CLOSE_ASSIGNED_EXTERNAL_CASE:
    'Permite cerrar el caso cuando todas sus solicitudes están emitidas, denegadas o cerradas sin emisión y los certificados son coherentes.',
  CONFIRM_EXTERNAL_SIGNATURE:
    'Permite a Dirección revisar la bandeja de pendientes y confirmar la firma del certificado externo aprobado; después el analista puede descargarlo.',
  VIEW_DIRECTOR_DASHBOARD:
    'Habilita el tablero de investigación: indicadores de proyectos, libros, publicaciones, grupos y redes, producción por departamento y publicaciones por año y cuartil.',
  ADMIN_PANEL:
    'Permite acceder al panel de administración: usuarios, roles y permisos, firmante, plantilla, catálogos e importación, parámetros, notificaciones, auditoría y respaldos. Solo SUPERADMIN puede administrar cuentas y permisos SUPERADMIN.',
};

export const PERMISSION_ORDER: string[] = [
  'VIEW_OWN_CONTEXT',
  'VIEW_OWN_PARTICIPATIONS',
  'VIEW_OWN_INTERNAL_REQUESTS',
  'CREATE_OWN_INTERNAL_REQUEST',
  'GENERATE_OWN_GROUPED_CERTIFICATE',
  'REGISTER_EXTERNAL_CASE',
  'VIEW_EXTERNAL_CASES',
  'VIEW_ASSIGNED_EXTERNAL_CASES',
  'ASSIGN_EXTERNAL_CASE',
  'START_ASSIGNED_EXTERNAL_CASE',
  'REVIEW_ASSIGNED_EXTERNAL_REQUEST',
  'DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE',
  'REGISTER_EXTERNAL_CLARIFICATION',
  'CLOSE_ASSIGNED_EXTERNAL_CASE',
  'CONFIRM_EXTERNAL_SIGNATURE',
  'VIEW_DIRECTOR_DASHBOARD',
  'ADMIN_PANEL',
];

export function roleLabel(role: string): string {
  return ROLE_HELP[role] ?? role;
}

export function permissionHelp(code: string): string {
  return PERMISSION_HELP[code] ?? 'Permiso funcional del módulo de certificados.';
}

export function permissionOrder(code: string): number {
  const index = PERMISSION_ORDER.indexOf(code);
  return index < 0 ? 999 : index;
}
