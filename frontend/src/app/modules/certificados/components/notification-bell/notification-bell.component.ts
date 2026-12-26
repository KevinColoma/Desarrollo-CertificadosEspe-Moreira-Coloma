/**
 * Archivo: notification-bell.component.ts. Modulo: certificados.
 * Campana reutilizable por el host, sin dependencias del layout ni permisos nuevos.
 */
import { Component, DestroyRef, ViewChild } from '@angular/core';
import { Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { OverlayPanel } from 'primeng/overlaypanel';
import { CertificateNotification, CertificateNotificationState } from '../../interfaces/certificate-notification.interface';
import { CertificateNotificationService } from '../../services/certificate-notification.service';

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
  state: CertificateNotificationState = { visible: false, items: [], total: 0, error: '' };
  opened = false;
  marking?: number;
  actionError = '';
  constructor(readonly notifications: CertificateNotificationService, private readonly router: Router,
              private readonly destroy: DestroyRef) {
    notifications.state$.pipe(takeUntilDestroyed(destroy)).subscribe(value => {
      this.state = value;
      if (!value.visible) { this.panel?.hide(); this.opened = false; this.actionError = ''; }
    });
  }
  toggle(event: Event) {
    if (!this.state.visible) return;
    this.actionError = '';
    this.panel?.toggle(event);
    if (!this.opened) this.notifications.refreshNow();
  }
  async go(item: CertificateNotification) {
    const target = item.kind === 'PENDING_SIGNATURE' ? '/certificados/firmas' : `/certificados/casos/${item.caseId}`;
    try { if (await this.router.navigateByUrl(target)) this.panel?.hide(); }
    catch { this.actionError = 'No se pudo abrir la pantalla. Inténtalo de nuevo.'; }
  }
  read(item: CertificateNotification) {
    if (this.marking !== undefined) return;
    this.marking = item.requestId; this.actionError = '';
    this.notifications.markRead(item.requestId).pipe(takeUntilDestroyed(this.destroy),
      finalize(() => this.marking = undefined)).subscribe({
        error: () => this.actionError = 'No se pudo marcar como leído. Inténtalo de nuevo.',
      });
  }
}
