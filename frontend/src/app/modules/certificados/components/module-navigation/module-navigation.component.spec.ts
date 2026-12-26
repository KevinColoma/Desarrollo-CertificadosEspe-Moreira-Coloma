/**
 * Archivo: module-navigation.component.spec.ts. Modulo: certificados.
 * Rutas reales lazy del modulo, entrada directa por rol y cancelacion de salida sucia.
 */
import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors, HttpResponse } from '@angular/common/http';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject, of } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { SessionPermissions } from 'src/app/core/auth/auth.types';
import { CertificateNavigationState } from './navigation-state';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';

describe('Navegación real del módulo Certificados', () => {
  let session: BehaviorSubject<SessionPermissions | null>;
  const roles = {
    teacher: ['VIEW_OWN_PARTICIPATIONS', 'GENERATE_OWN_GROUPED_CERTIFICATE'],
    analyst: ['VIEW_ASSIGNED_EXTERNAL_CASES', 'REGISTER_EXTERNAL_CASE'],
    director: ['VIEW_DIRECTOR_DASHBOARD', 'CONFIRM_EXTERNAL_SIGNATURE'],
  };
  beforeEach(() => {
    session = new BehaviorSubject<SessionPermissions | null>({ revision: 1, permissions: [] });
    TestBed.configureTestingModule({
      imports: [NoopAnimationsModule],
      providers: [
        { provide: TECHNICAL_PDF_PREVIEW, useValue: true },
        provideRouter([{ path: 'certificados', loadChildren: () => import('../../certificados.module').then(m => m.CertificadosModule) }]),
        provideHttpClient(withInterceptors([req => {
          const body = req.url.endsWith('/participations') ? { items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }
            : req.url.endsWith('/dashboard') ? { totalProjects: 2, finishedProjects: 1, ongoingProjects: 1, departments: [] }
            : /\/administrative-cases\/\d+$/.test(req.url) ? { caseInfo: { caseId: 12000, state: 'EN_REVISION', personId: 7701,
              applicantName: 'Exdocente Demo' }, summary: '', requests: [] }
            : { content: [], page: 0, size: 20, totalElements: 0 };
          return of(new HttpResponse({ body }));
        }])),
        { provide: AuthService, useValue: { isLocalMode: () => true, sessionPermissions$: session,
          hasPermission: (permission: string) => session.value?.permissions.includes(permission) } },
      ],
    });
  });
  afterEach(() => session.complete());
  for (const [role, permissions] of Object.entries(roles)) {
    for (const path of ['', '/recepcion', '/casos', '/casos/12000', '/dashboard', '/firmas']) {
      it(`${role}: entrada directa ${path || '/'} y regreso a un padre autorizado`, async () => {
        session.next({ revision: 1, permissions });
        const harness = await RouterTestingHarness.create('/certificados' + path);
        harness.detectChanges();
        const button: HTMLButtonElement | null = harness.routeNativeElement!.querySelector('nav[aria-label^="Regreso"] button');
        if (!path) {
          expect(button).toBeNull();
          const text = harness.routeNativeElement!.textContent!;
          expect(text).not.toContain('Acceso no autorizado');
          if (role === 'director') expect(text).not.toContain('Registrar caso externo');
          if (role === 'teacher') expect(text).toContain('Mis participaciones');
        } else {
          const nav = button!.parentElement!;
          expect(getComputedStyle(nav).display).toBe('flex');
          expect(getComputedStyle(nav).alignItems).toBe('center');
          const label = nav.querySelector('span.text-color-secondary')!.getBoundingClientRect();
          const bounds = button!.getBoundingClientRect();
          expect(Math.abs((label.top + label.bottom - bounds.top - bounds.bottom) / 2)).toBeLessThan(1);
          expect(button).not.toBeNull(); button!.click();
          await harness.fixture.whenStable();
          harness.detectChanges();
          expect(TestBed.inject(Router).url).toBe(path === '/casos/12000' && role === 'analyst'
            ? '/certificados/casos' : '/certificados');
          expect(harness.routeNativeElement!.querySelectorAll('nav[aria-label^="Regreso"] button').length)
            .toBe(path === '/casos/12000' && role === 'analyst' ? 1 : 0);
        }
      });
    }
  }
  it('cancela la navegación normal con formulario sucio y conserva su texto', async () => {
    session.next({ revision: 1, permissions: roles.analyst });
    const harness = await RouterTestingHarness.create('/certificados/recepcion');
    const input = harness.routeNativeElement!.querySelector('input[formcontrolname="sender"]') as HTMLInputElement;
    input.value = 'unsaved@example.test'; input.dispatchEvent(new Event('input')); harness.detectChanges();
    const confirm = spyOn(window, 'confirm').and.returnValue(false);
    const router = TestBed.inject(Router);
    expect(await router.navigateByUrl('/certificados/casos')).toBeFalse();
    expect(input.value).toBe('unsaved@example.test'); expect(router.url).toBe('/certificados/recepcion');
    expect(confirm).toHaveBeenCalled();
    confirm.and.returnValue(true);
    expect(await router.navigateByUrl('/certificados/casos')).toBeTrue();
  });
  it('no sale durante una operación pendiente aunque el usuario fuerce la URL', async () => {
    session.next({ revision: 1, permissions: roles.director });
    const harness = await RouterTestingHarness.create('/certificados/firmas');
    const remove = TestBed.inject(CertificateNavigationState).add(() => ({ busy: true }));
    harness.detectChanges();
    expect((harness.routeNativeElement!.querySelector('nav button') as HTMLButtonElement).disabled).toBeTrue();
    expect(await TestBed.inject(Router).navigateByUrl('/certificados/dashboard')).toBeFalse();
    remove();
  });
});
