/**
 * Archivo: app.topbar.component.spec.ts. Modulo: certificados.
 * Comprueba el perfil visible y el cierre de sesion desde el layout de SIGI.
 */
import { CommonModule } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RippleModule } from 'primeng/ripple';
import { TooltipModule } from 'primeng/tooltip';
import { BehaviorSubject, of } from 'rxjs';
import { AuthService } from '../core/service/auth.service';
import { AppTopbarComponent } from './app.topbar.component';

describe('AppTopbarComponent', () => {
  it('renders the identity and roles returned by the server and delegates logout', async () => {
    const pending = new BehaviorSubject(false);
    const logout = jasmine.createSpy('logout');
    await TestBed.configureTestingModule({
      declarations: [AppTopbarComponent],
      imports: [CommonModule, RippleModule, TooltipModule],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: {
          globalUser$: of({ nombres: 'Carlos Andrade Demo' }),
          roles$: of(['DOCENTE', 'SOLICITANTE']),
          sessionError$: of(''),
          logoutPending$: pending,
          logout,
        } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AppTopbarComponent);
    fixture.detectChanges();
    const bar: HTMLElement = fixture.nativeElement;
    expect(bar.textContent).toContain('Carlos Andrade Demo');
    expect(bar.textContent).toContain('DOCENTE, SOLICITANTE');
    const button = bar.querySelector('button')!;
    button.click();
    expect(logout).toHaveBeenCalledTimes(1);

    pending.next(true);
    fixture.detectChanges();
    expect(button.disabled).toBeTrue();
  });
});
