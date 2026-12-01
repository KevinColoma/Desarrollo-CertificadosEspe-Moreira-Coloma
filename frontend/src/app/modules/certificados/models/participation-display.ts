/**
 * Archivo: participation-display.ts. Modulo: certificados.
 * Traduce etiquetas y presenta fechas locales sin convertir la zona horaria.
 */
import { ParticipationCategory, ParticipationStatus } from '../interfaces/participation-api.interface';

export const CATEGORY_LABELS: Record<ParticipationCategory, string> = {
  PROYECTO: 'Proyecto',
  LIBRO: 'Libro',
  PUBLICACION: 'Publicación',
  GRUPO: 'Grupo',
  RED: 'Red',
};

export const STATUS_LABELS: Record<ParticipationStatus, string> = {
  REGISTRADA: 'Registrada',
  COMPLETADA: 'Completada',
  ABANDONADA: 'Abandonada',
  ANULADA: 'Anulada',
};

export function formatLocalDate(value: string | null, full: boolean): string {
  if (value === null) {
    return 'No registrado';
  }
  const [date, time] = value.split('T');
  const [year, month, day] = date.split('-');
  const formattedDate = `${day}/${month}/${year}`;
  return full && time ? `${formattedDate} ${time.split('.')[0]}` : formattedDate;
}
