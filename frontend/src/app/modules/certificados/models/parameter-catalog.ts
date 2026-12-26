/**
 * Archivo: parameter-catalog.ts. Modulo: certificados.
 * Agrupación, etiquetas en español y ayuda de los parámetros de configuración del sistema.
 */

export interface ParameterInfo {
  label: string;
  help: string;
}

export interface ParameterGroupDefinition {
  key: string;
  title: string;
  description: string;
  codes: string[];
}

export const PARAMETER_INFO: Record<string, ParameterInfo> = {
  SEGURIDAD_MAX_INTENTOS: {
    label: 'Intentos fallidos permitidos',
    help: 'Número de intentos fallidos consecutivos antes de bloquear temporalmente la cuenta. El cambio se aplica en el siguiente intento de inicio de sesión.',
  },
  SEGURIDAD_BLOQUEO_MINUTOS: {
    label: 'Minutos de bloqueo de cuenta',
    help: 'Tiempo que la cuenta permanece bloqueada tras superar los intentos permitidos. Al finalizar el plazo, el contador se reinicia.',
  },
  SEGURIDAD_LONGITUD_MINIMA_CLAVE: {
    label: 'Longitud mínima de contraseña',
    help: 'Cantidad mínima de caracteres exigida al crear o cambiar una contraseña. Además debe incluir al menos una letra y un número, sin espacios.',
  },
  CERTIFICADO_PREFIJO: {
    label: 'Prefijo del identificador de certificados',
    help: 'Texto que antecede al identificador generado automáticamente (formato PREFIJO-AAAA-NÚMERO_SOLICITUD), por ejemplo CERT-2026-15001. Se aplica a las emisiones nuevas.',
  },
  CERTIFICADO_MAX_GRUPAL: {
    label: 'Máximo de participaciones por certificado agrupado',
    help: 'Cantidad máxima de participaciones que un docente puede seleccionar para generar un certificado agrupado (entre 1 y 100).',
  },
  FIRMA_REQUERIDA_EXTERNA: {
    label: 'Firma obligatoria en certificados externos',
    help: 'Si está activado, las solicitudes externas aprobadas pasan a pendientes de firma del Director de Investigación antes de emitirse; si se desactiva, se emiten al aprobarse.',
  },
  NOTIFICACIONES_HABILITADAS: {
    label: 'Notificaciones del módulo',
    help: 'Activa o desactiva la bandeja de avisos por firma de certificados para analistas y dirección.',
  },
  PLANTILLA_ACTIVA: {
    label: 'Plantilla activa del certificado',
    help: 'Código de la plantilla HTML usada para renderizar los certificados; debe existir en la sección Plantilla.',
  },
};

export const PARAMETER_GROUPS: ParameterGroupDefinition[] = [
  {
    key: 'security',
    title: 'Seguridad y acceso',
    description: 'Bloqueo por intentos fallidos, duración del bloqueo y política de contraseñas.',
    codes: ['SEGURIDAD_MAX_INTENTOS', 'SEGURIDAD_BLOQUEO_MINUTOS', 'SEGURIDAD_LONGITUD_MINIMA_CLAVE'],
  },
  {
    key: 'documents',
    title: 'Documentos y formatos',
    description: 'Plantilla activa, identificador de certificados y límite de certificados agrupados.',
    codes: ['PLANTILLA_ACTIVA', 'CERTIFICADO_PREFIJO', 'CERTIFICADO_MAX_GRUPAL'],
  },
  {
    key: 'flow',
    title: 'Flujo y notificaciones',
    description: 'Reglas de firma de certificados externos y avisos del módulo.',
    codes: ['FIRMA_REQUERIDA_EXTERNA', 'NOTIFICACIONES_HABILITADAS'],
  },
];

export function parameterLabel(key: string): string {
  return PARAMETER_INFO[key]?.label ?? key;
}

export function parameterHelp(key: string): string {
  return PARAMETER_INFO[key]?.help ?? 'Parámetro de configuración del módulo.';
}
