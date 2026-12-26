/**
 * Archivo: certificate-notification.service.spec.ts. Modulo: certificados.
 * Comprueba sondeo unico, CSRF, errores y cancelacion/aislamiento entre sesiones.
 */
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { HttpHeaders } from '@angular/common/http';
import { BehaviorSubject } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { SessionPermissions } from 'src/app/core/auth/auth.types';
import { TECHNICAL_PDF_PREVIEW } from '../models/technical-pdf-feature';
import { CertificateNotificationInbox, CertificateNotificationState } from '../interfaces/certificate-notification.interface';
import { CertificateNotificationService } from './certificate-notification.service';

describe('CertificateNotificationService', () => {
  let service: CertificateNotificationService;
  let http: HttpTestingController;
  let context: BehaviorSubject<SessionPermissions | null>;
  let auth: { isLocalMode: jasmine.Spy; sessionPermissions$: BehaviorSubject<SessionPermissions | null>; expireLocalSession: jasmine.Spy };
  let state: CertificateNotificationState;
  const path = '/api/v1.0/private/certificate-notifications';
  const signed: CertificateNotificationInbox = { total: 1, items: [{ requestId: 10000, caseId: 12000,
    kind: 'SIGNED_CERTIFICATE', message: 'El PDF está disponible.', occurredAt: '2026-12-13T10:00:00' }] };
  const activate = (revision = 1, permission = 'VIEW_ASSIGNED_EXTERNAL_CASES') =>
    context.next({ revision, permissions: [permission] });
  beforeEach(() => {
    context = new BehaviorSubject<SessionPermissions | null>(null);
    auth = { isLocalMode: jasmine.createSpy().and.returnValue(true), sessionPermissions$: context,
      expireLocalSession: jasmine.createSpy().and.callFake(() => context.next(null)) };
    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
      providers: [{ provide: AuthService, useValue: auth }, { provide: TECHNICAL_PDF_PREVIEW, useValue: true },
        { provide: LocalSessionClient, useValue: {
          withFreshCsrf: (send: (options: { withCredentials: boolean; headers: HttpHeaders }) => unknown) =>
            send({ withCredentials: true, headers: new HttpHeaders().set('X-XSRF-TOKEN', 'synthetic-token') }),
        } }],
    });
  });
  const create = () => {
    service = TestBed.inject(CertificateNotificationService);
    http = TestBed.inject(HttpTestingController);
    service.state$.subscribe(value => state = value);
  };
  afterEach(() => { context.next(null); http.verify(); context.complete(); });
  it('polls once for multiple bell subscribers every 15 seconds and ignores unchanged session contexts', fakeAsync(() => {
    create(); activate(1, 'CONFIRM_EXTERNAL_SIGNATURE'); tick(0);
    service.state$.subscribe(); service.state$.subscribe();
    const first = http.expectOne(path); expect(first.request.withCredentials).toBeTrue(); first.flush(signed);
    context.next({ revision: 1, permissions: ['CONFIRM_EXTERNAL_SIGNATURE'] });
    tick(14999); http.expectNone(path);
    tick(1); http.expectOne(path).flush({ items: [], total: 0 });
    expect(state.total).toBe(0); expect(state.visible).toBeTrue();
    context.next(null);
  }));
  it('does not poll for teachers, anonymous users, normal builds or WSO2', fakeAsync(() => {
    TestBed.overrideProvider(TECHNICAL_PDF_PREVIEW, { useValue: false });
    create(); activate(); tick(30000); http.expectNone(path); expect(state.visible).toBeFalse();
  }));
  it('does not poll in WSO2 even if the synthetic frontend flag is enabled', fakeAsync(() => {
    auth.isLocalMode.and.returnValue(false); create(); activate(); tick(15000);
    http.expectNone(path); expect(state.visible).toBeFalse();
  }));
  it('does not poll for a teacher session in the synthetic build', fakeAsync(() => {
    create(); activate(1, 'VIEW_OWN_PARTICIPATIONS'); tick(15000);
    http.expectNone(path); expect(state.items).toEqual([]); expect(state.visible).toBeFalse();
  }));
  it('cancels old requests and clears all notices before another actor logs in', fakeAsync(() => {
    create(); activate(); tick(0); http.expectOne(path).flush(signed);
    tick(15000); const old = http.expectOne(path);
    context.next(null); expect(old.cancelled).toBeTrue(); expect(state.total).toBe(0);
    activate(2, 'CONFIRM_EXTERNAL_SIGNATURE'); expect(state.items).toEqual([]);
    tick(0); http.expectOne(path).flush({ items: [], total: 0 }); expect(state.total).toBe(0);
    context.next(null);
  }));
  it('keeps confirmed notices through transient failures and retries on the next tick', fakeAsync(() => {
    create(); activate(); tick(0); http.expectOne(path).flush(signed);
    tick(15000); http.expectOne(path).flush({}, { status: 503, statusText: 'Unavailable' });
    expect(state.total).toBe(1); expect(state.error).toContain('reintentará');
    tick(15000); http.expectOne(path).flush({ items: [], total: 0 }); expect(state.error).toBe('');
    context.next(null);
  }));
  for (const status of [401, 403, 404]) {
    it(`clears notices and stops polling after ${status}`, fakeAsync(() => {
      create(); activate(); tick(0);
      http.expectOne(path).flush({}, { status, statusText: 'Denied' });
      expect(state.visible).toBeFalse(); expect(state.items).toEqual([]);
      tick(30000); http.expectNone(path);
      if (status === 401) expect(auth.expireLocalSession).toHaveBeenCalledWith(1);
    }));
  }
  it('marks read with CSRF only after confirmation and suppresses a stale GET response', fakeAsync(() => {
    create(); activate(); tick(0); http.expectOne(path).flush(signed);
    tick(15000); const stale = http.expectOne(path);
    service.markRead(10000).subscribe();
    const read = http.expectOne(path + '/10000/read');
    expect(read.request.headers.get('X-XSRF-TOKEN')).toBe('synthetic-token');
    expect(read.request.withCredentials).toBeTrue();
    expect(state.total).toBe(1);
    read.flush(null); expect(state.total).toBe(0);
    stale.flush(signed); expect(state.total).toBe(0); expect(state.items).toEqual([]);
    context.next(null);
  }));
  it('does not dismiss a notice on a failed write and cancels writes at logout', fakeAsync(() => {
    create(); activate(); tick(0); http.expectOne(path).flush(signed);
    let failed = false;
    service.markRead(10000).subscribe({ error: () => failed = true });
    http.expectOne(path + '/10000/read').flush({}, { status: 503, statusText: 'Unavailable' });
    expect(failed).toBeTrue(); expect(state.total).toBe(1);
    service.markRead(10000).subscribe();
    const read = http.expectOne(path + '/10000/read');
    context.next(null); expect(read.cancelled).toBeTrue(); expect(state.total).toBe(0);
  }));
  it('cannot dismiss a pending-signature notice or an unknown request', fakeAsync(() => {
    create(); activate(1, 'CONFIRM_EXTERNAL_SIGNATURE'); tick(0);
    http.expectOne(path).flush({ ...signed, items: [{ ...signed.items[0], kind: 'PENDING_SIGNATURE' }] });
    service.markRead(10000).subscribe(); service.markRead(99999).subscribe();
    http.expectNone(path + '/10000/read'); http.expectNone(path + '/99999/read');
    expect(state.total).toBe(1);
    context.next(null);
  }));
  it('does not send a deferred read action created by a previous session', fakeAsync(() => {
    create(); activate(); tick(0); http.expectOne(path).flush(signed);
    const oldAction = service.markRead(10000);
    context.next(null);
    activate(2); tick(0); http.expectOne(path).flush({ items: [], total: 0 });
    oldAction.subscribe(); http.expectNone(path + '/10000/read');
    expect(state.total).toBe(0);
    context.next(null);
  }));
});
