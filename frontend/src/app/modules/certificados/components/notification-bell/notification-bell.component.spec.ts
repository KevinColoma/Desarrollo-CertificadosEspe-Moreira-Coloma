/**
 * Archivo: notification-bell.component.spec.ts. Modulo: certificados.
 * Campana, estados vacios, acciones por aviso y navegacion protegida por el router.
 */
import { TestBed, ComponentFixture } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router } from '@angular/router';
import { BehaviorSubject, of } from 'rxjs';
import { NotificationBellModule } from './notification-bell.module';
import { NotificationBellComponent } from './notification-bell.component';
import { CertificateNotificationService } from '../../services/certificate-notification.service';
import { CertificateNotification, CertificateNotificationState } from '../../interfaces/certificate-notification.interface';

describe('NotificationBellComponent', () => {
  let fixture: ComponentFixture<NotificationBellComponent>;
  let state: BehaviorSubject<CertificateNotificationState>;
  let service: { state$: BehaviorSubject<CertificateNotificationState>; refreshNow: jasmine.Spy;
    markRead: jasmine.Spy; markAllRead: jasmine.Spy };
  let router: jasmine.SpyObj<Router>;
  const pending: CertificateNotification = { id: 5, kind: 'PENDING_SIGNATURE', title: 'Firma pendiente',
    message: 'Tienes un certificado pendiente de firma.', route: '/certificados/firmas', caseId: 12000,
    requestId: 10000, occurredAt: '2026-12-13T10:00:00', read: false };

  beforeEach(() => {
    state = new BehaviorSubject<CertificateNotificationState>({ visible: true, items: [pending], total: 1,
      unread: 1, error: '' });
    service = { state$: state, refreshNow: jasmine.createSpy(), markRead: jasmine.createSpy().and.returnValue(of(void 0)),
      markAllRead: jasmine.createSpy().and.returnValue(of(void 0)) };
    router = jasmine.createSpyObj('Router', ['navigateByUrl']); router.navigateByUrl.and.resolveTo(true);
    TestBed.configureTestingModule({
      imports: [NotificationBellModule, NoopAnimationsModule],
      providers: [{ provide: CertificateNotificationService, useValue: service }, { provide: Router, useValue: router }],
    });
    fixture = TestBed.createComponent(NotificationBellComponent); fixture.detectChanges();
  });
  afterEach(() => { fixture.destroy(); state.complete(); });
  const open = async () => {
    fixture.nativeElement.querySelector('button.notification-bell').click();
    fixture.detectChanges(); await fixture.whenStable(); fixture.detectChanges();
  };

  it('shows the unread count, opens the panel and navigates to the notice route', async () => {
    expect(fixture.nativeElement.textContent).toContain('1');
    await open();
    expect(document.body.textContent).toContain(pending.title);
    expect(document.body.textContent).toContain(pending.message);
    expect(document.body.textContent).toContain('Ir a firmas pendientes');
    await fixture.componentInstance.go(pending);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/certificados/firmas');
  });

  it('marks a notice read and marks all notices read', async () => {
    await open();
    fixture.componentInstance.read(pending);
    expect(service.markRead).toHaveBeenCalledOnceWith(5);
    fixture.componentInstance.readAll();
    expect(service.markAllRead).toHaveBeenCalled();
    const signed = { ...pending, id: 6, kind: 'SIGNED_CERTIFICATE' as const, route: '/certificados/casos/12',
      title: 'Certificado firmado', read: false };
    state.next({ visible: true, items: [signed], total: 1, unread: 1, error: '' }); fixture.detectChanges();
    await fixture.componentInstance.go(signed);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/certificados/casos/12');
    expect(fixture.componentInstance.actionLabel('INTERNAL_CERTIFICATE_ISSUED')).toBe('Ver mis certificados');
    expect(fixture.componentInstance.actionLabel('ACCOUNT_ROLES_UPDATED')).toBe('Ir al inicio');
    expect(fixture.componentInstance.actionLabel('SIGNED_CERTIFICATE')).toBe('Abrir caso');
    expect(fixture.componentInstance.icon('CASE_ASSIGNED')).toBe('pi pi-bell');
    expect(fixture.componentInstance.icon('REQUEST_DENIED')).toBe('pi pi-exclamation-circle');
    expect(fixture.componentInstance.icon('CASE_CLOSED')).toBe('pi pi-lock');
    expect(fixture.componentInstance.icon('ACCOUNT_CREATED')).toBe('pi pi-user');
    expect(fixture.componentInstance.icon('SIGNED_CERTIFICATE')).toBe('pi pi-check-circle');
  });

  it('rejects notices without a safe route and ignores duplicate actions', async () => {
    await open();
    await fixture.componentInstance.go({ ...pending, route: 'https://example.invalid' });
    expect(router.navigateByUrl).not.toHaveBeenCalled();
    expect(fixture.componentInstance.actionError).toContain('pantalla disponible');
    const readItem = { ...pending, read: true };
    fixture.componentInstance.read(readItem);
    expect(service.markRead).not.toHaveBeenCalled();
    fixture.componentInstance.marking = 1;
    fixture.componentInstance.read(pending);
    fixture.componentInstance.readAll();
    expect(service.markAllRead).not.toHaveBeenCalled();
    expect(router.navigateByUrl).not.toHaveBeenCalled();
  });

  it('shows the empty message, removes the badge and hides the bell without a session', async () => {
    state.next({ visible: true, items: [], total: 0, unread: 0, error: '' }); fixture.detectChanges(); await open();
    expect(document.body.textContent).toContain('No tienes notificaciones pendientes');
    expect(fixture.nativeElement.querySelector('.notification-count')).toBeNull();
    state.next({ visible: false, items: [], total: 0, unread: 0, error: '' }); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.notification-bell')).toBeNull();
    fixture.componentInstance.toggle(new Event('click'));
  });

  it('keeps the panel when navigation is cancelled by the existing form guard', async () => {
    await open(); router.navigateByUrl.and.resolveTo(false);
    const hide = spyOn(fixture.componentInstance.panel!, 'hide');
    await fixture.componentInstance.go(pending);
    expect(hide).not.toHaveBeenCalled(); expect(service.markRead).not.toHaveBeenCalled();
  });

  it('formats the notice timestamp', () => {
    expect(fixture.componentInstance.formatDate('2026-12-13T10:00:00')).toBe('13/12/2026 10:00:00');
    expect(fixture.componentInstance.formatDate('')).toBe('');
  });
});
