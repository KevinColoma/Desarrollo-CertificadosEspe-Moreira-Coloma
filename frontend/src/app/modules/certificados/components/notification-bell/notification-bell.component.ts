/**
 * Archivo: notification-bell.component.ts. Modulo: certificados.
 * Campana reutilizable por el host para avisos personales de cualquier rol.
 */
import { Component, DestroyRef, ViewChild } from '@angular/core';
import { Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { OverlayPanel } from 'primeng/overlaypanel';
import { CertificateNotification, CertificateNotificationKind, CertificateNotificationState }
  from '../../interfaces/certificate-notification.interface';
import { CertificateNotificationService } from '../../services/certificate-notification.service';
import { formatLocalDate } from '../../models/participation-display';

let nextPanelId = 0;

@Component({
  selector: 'app-notification-bell',
  templateUrl: './notification-bell.component.html',
  styleUrls: ['./notification-bell.component.scss'],
  host: { '[style.display]': "state.visible ? null : 'none'" },
})
export class NotificationBellComponent {
  @ViewChild('panel') panel?: OverlayPanel;
  readonly panelId = `certificate-notifications-${++nextPanelId}`;
  state: CertificateNotificationState = { visible: false, items: [], total: 0, unread: 0, error: '' };
  opened = false;
  marking?: number;
  markingAll = false;
  actionError = '';

  constructor(readonly notifications: CertificateNotificationService, private readonly router: Router,
              private readonly destroy: DestroyRef) {
    notifications.state$.pipe(takeUntilDestroyed(destroy)).subscribe(value => {
      this.state = value;
      if (!value.visible) { this.panel?.hide(); this.opened = false; this.actionError = ''; }
    });
  }

  toggle(event: Event): void {
    if (!this.state.visible) return;
    this.actionError = '';
    this.panel?.toggle(event);
    if (!this.opened) this.notifications.refreshNow();
  }

  async go(item: CertificateNotification): Promise<void> {
    const target = item.route;
    if (!target || !target.startsWith('/certificados')) {
      this.actionError = 'El aviso no tiene una pantalla disponible.';
      return;
    }
    try {
      if (await this.router.navigateByUrl(target)) this.panel?.hide();
    } catch {
      this.actionError = 'No se pudo abrir la pantalla. Inténtalo de nuevo.';
    }
  }

  read(item: CertificateNotification): void {
    if (item.read || this.marking !== undefined) return;
    this.marking = item.id;
    this.actionError = '';
    this.notifications.markRead(item.id).pipe(takeUntilDestroyed(this.destroy),
      finalize(() => this.marking = undefined)).subscribe({
        error: () => this.actionError = 'No se pudo marcar como leído. Inténtalo de nuevo.',
      });
  }

  readAll(): void {
    if (this.markingAll || this.marking !== undefined || this.state.unread <= 0) return;
    this.markingAll = true;
    this.actionError = '';
    this.notifications.markAllRead().pipe(takeUntilDestroyed(this.destroy),
      finalize(() => this.markingAll = false)).subscribe({
        error: () => this.actionError = 'No se pudieron marcar los avisos como leídos. Inténtalo de nuevo.',
      });
  }

  icon(kind: CertificateNotificationKind): string {
    switch (kind) {
      case 'PENDING_SIGNATURE': return 'pi pi-file-edit';
      case 'SIGNED_CERTIFICATE':
      case 'INTERNAL_CERTIFICATE_ISSUED':
      case 'GROUPED_CERTIFICATE_ISSUED': return 'pi pi-check-circle';
      case 'REQUEST_OBSERVED':
      case 'REQUEST_DENIED': return 'pi pi-exclamation-circle';
      case 'CASE_CLOSED': return 'pi pi-lock';
      case 'ACCOUNT_CREATED':
      case 'ACCOUNT_ROLES_UPDATED':
      case 'ACCOUNT_STATUS_UPDATED':
      case 'ACCOUNT_PASSWORD_RESET': return 'pi pi-user';
      default: return 'pi pi-bell';
    }
  }

  actionLabel(kind: CertificateNotificationKind): string {
    if (kind === 'PENDING_SIGNATURE') return 'Ir a firmas pendientes';
    if (kind === 'INTERNAL_CERTIFICATE_ISSUED' || kind === 'GROUPED_CERTIFICATE_ISSUED') return 'Ver mis certificados';
    if (kind.startsWith('ACCOUNT_')) return 'Ir al inicio';
    return 'Abrir caso';
  }

  formatDate(value: string): string {
    return value ? formatLocalDate(value, true) : '';
  }
}
