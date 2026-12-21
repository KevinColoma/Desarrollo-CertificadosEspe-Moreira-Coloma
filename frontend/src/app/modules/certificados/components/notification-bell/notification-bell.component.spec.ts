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
import { CertificateNotificationState } from '../../interfaces/certificate-notification.interface';

describe('NotificationBellComponent', () => {
  let fixture: ComponentFixture<NotificationBellComponent>;
  let state: BehaviorSubject<CertificateNotificationState>;
  let service: { state$: BehaviorSubject<CertificateNotificationState>; refreshNow: jasmine.Spy; markRead: jasmine.Spy };
  let router: jasmine.SpyObj<Router>;
  const pending = { requestId: 10000, caseId: 12000, kind: 'PENDING_SIGNATURE' as const,
    message: 'Tienes un certificado pendiente de firma.', occurredAt: '2026-12-13T10:00:00' };
  beforeEach(() => {
    state = new BehaviorSubject<CertificateNotificationState>({ visible: true, items: [pending], total: 1, error: '' });
    service = { state$: state, refreshNow: jasmine.createSpy(), markRead: jasmine.createSpy().and.returnValue(of(void 0)) };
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
  it('shows the real count and pending action but cannot mark director notices as read', async () => {
    expect(fixture.nativeElement.textContent).toContain('1');
    await open();
    expect(document.body.textContent).toContain(pending.message);
    expect(document.body.textContent).toContain('Ir a firmas pendientes');
    expect(document.body.textContent).not.toContain('Marcar como leído');
    await fixture.componentInstance.go(pending);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/certificados/firmas');
  });
  it('opens the analyst case and offers an explicit read action', async () => {
    const signed = { ...pending, kind: 'SIGNED_CERTIFICATE' as const, message: 'El PDF está disponible.' };
    state.next({ visible: true, items: [signed], total: 1, error: '' }); fixture.detectChanges(); await open();
    expect(document.body.textContent).toContain('Marcar como leído');
    fixture.componentInstance.read(signed); expect(service.markRead).toHaveBeenCalledOnceWith(10000);
    await fixture.componentInstance.go(signed); expect(router.navigateByUrl).toHaveBeenCalledWith('/certificados/casos/12000');
  });
  it('shows the empty message, removes the badge and hides the bell without a session', async () => {
    state.next({ visible: true, items: [], total: 0, error: '' }); fixture.detectChanges(); await open();
    expect(document.body.textContent).toContain('No tienes notificaciones pendientes');
    expect(fixture.nativeElement.querySelector('.notification-count')).toBeNull();
    state.next({ visible: false, items: [], total: 0, error: '' }); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.notification-bell')).toBeNull();
  });
  it('keeps the panel when navigation is cancelled by the existing form guard', async () => {
    await open(); router.navigateByUrl.and.resolveTo(false);
    const hide = spyOn(fixture.componentInstance.panel!, 'hide');
    await fixture.componentInstance.go(pending);
    expect(hide).not.toHaveBeenCalled(); expect(service.markRead).not.toHaveBeenCalled();
  });
});
