/**
 * Archivo: notification-bell.module.ts. Modulo: certificados.
 * Exporta solo la campana para integrarla al host sin cargar las rutas del modulo.
 */
import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { OverlayPanelModule } from 'primeng/overlaypanel';
import { NotificationBellComponent } from './notification-bell.component';

@NgModule({
  declarations: [NotificationBellComponent],
  imports: [CommonModule, OverlayPanelModule],
  exports: [NotificationBellComponent],
})
export class NotificationBellModule {}
