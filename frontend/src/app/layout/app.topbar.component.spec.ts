/**
 * Archivo: app.topbar.component.spec.ts. Modulo: certificados.
 * Comprueba el perfil visible y el cierre de sesion desde el layout de SIGI.
 */
import { CommonModule } from '@angular/common';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { WritableSignal, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RippleModule } from 'primeng/ripple';
import { TooltipModule } from 'primeng/tooltip';
import { BehaviorSubject, of } from 'rxjs';
import { AuthService } from '../core/service/auth.service';
import { AppTopbarComponent } from './app.topbar.component';
import { ColorScheme, LayoutService } from './service/app.layout.service';
import { NotificationBellModule } from '../modules/certificados/components/notification-bell/notification-bell.module';

describe('AppTopbarComponent', () => {
  let fixture: ComponentFixture<AppTopbarComponent>;
  let pending: BehaviorSubject<boolean>;
  let logout: jasmine.Spy;
  let config: WritableSignal<{ colorScheme: ColorScheme; topbarTheme: string }>;
  let state: { topbarMenuActive: boolean };

  beforeEach(async () => {
    pending = new BehaviorSubject(false);
    logout = jasmine.createSpy('logout');
    config = signal({ colorScheme: 'light', topbarTheme: 'green' });
    state = { topbarMenuActive: false };
    await TestBed.configureTestingModule({
      declarations: [AppTopbarComponent],
      imports: [CommonModule, HttpClientTestingModule, RippleModule, TooltipModule, NotificationBellModule],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: {
          globalUser$: of({ nombres: 'Carlos Andrade Demo' }),
          roles$: of(['DOCENTE', 'SOLICITANTE']),
          sessionError$: of(''),
          sessionPermissions$: of(null),
          logoutPending$: pending,
          isLocalMode: () => true,
          isPasswordChangeRequired: () => false,
          logout,
        } },
        { provide: LayoutService, useValue: {
          config, state,
          onTopbarMenuToggle: () => { state.topbarMenuActive = !state.topbarMenuActive; },
          toggleColorScheme: () => { config.update(value => ({ ...value, colorScheme: 'dark' })); },
        } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AppTopbarComponent);
    const host: HTMLElement = fixture.nativeElement;
    host.classList.add('layout-topbar-green');
    host.style.colorScheme = 'light';
    host.style.setProperty('--text-color', '#212529');
    host.style.setProperty('--text-color-secondary', '#6c757d');
    fixture.detectChanges();
  });

  it('renders the identity and roles returned by the server and delegates logout', () => {
    const bar: HTMLElement = fixture.nativeElement;
    expect(bar.textContent).toContain('Carlos Andrade Demo');
    expect(bar.textContent).toContain('DOCENTE, SOLICITANTE');
    const button = bar.querySelector<HTMLButtonElement>('.topbar-logout')!;
    button.click();
    expect(logout).toHaveBeenCalledTimes(1);

    pending.next(true);
    fixture.detectChanges();
    expect(button.disabled).toBeTrue();
  });

  it('uses the existing white topbar token only with the light green bar', () => {
    const host: HTMLElement = fixture.nativeElement;
    const topbar = host.querySelector('.layout-topbar')!;
    const profile = host.querySelector('.topbar-profile')!;
    const roles = host.querySelector('.topbar-profile-roles')!;
    const name = profile.querySelector('.font-semibold')!;
    const profileIcon = profile.querySelector('.pi-user')!;
    const logoutButton = host.querySelector('.topbar-logout')!;
    const logoutIcon = logoutButton.querySelector('.pi-sign-out')!;

    expect(getComputedStyle(topbar).backgroundColor).toBe('rgb(25, 135, 84)');
    for (const element of [name, roles, profileIcon, logoutButton, logoutIcon]) {
      expect(getComputedStyle(element).color).toBe('rgb(255, 255, 255)');
    }
    expect(parseFloat(getComputedStyle(name).fontSize)).toBeGreaterThan(parseFloat(getComputedStyle(roles).fontSize));

    config.update(value => ({ ...value, colorScheme: 'dark' }));
    fixture.detectChanges();
    // El estado cambia antes de que termine de cargar la hoja oscura.
    expect(getComputedStyle(name).color).toBe('rgb(255, 255, 255)');
    expect(getComputedStyle(roles).color).toBe('rgb(255, 255, 255)');
    host.style.colorScheme = 'dark';
    host.style.setProperty('--text-color', 'rgba(255, 255, 255, 0.87)');
    host.style.setProperty('--text-color-secondary', 'rgba(255, 255, 255, 0.6)');
    fixture.detectChanges();
    expect(topbar.classList.contains('topbar-espe-light')).toBeFalse();
    expect(getComputedStyle(name).color).toBe('rgba(255, 255, 255, 0.87)');
    expect(getComputedStyle(roles).color).toBe('rgba(255, 255, 255, 0.6)');
    expect(host.querySelector('.topbar-profile-toggle')).toBeNull();

    config.update(value => ({ ...value, colorScheme: 'light' }));
    fixture.detectChanges();
    // Tampoco anticipar el blanco al regresar al tema claro.
    expect(getComputedStyle(name).color).toBe('rgba(255, 255, 255, 0.87)');
    expect(getComputedStyle(roles).color).toBe('rgba(255, 255, 255, 0.6)');
    host.style.colorScheme = 'light';
    host.style.setProperty('--text-color', '#212529');
    host.style.setProperty('--text-color-secondary', '#6c757d');
    expect(getComputedStyle(name).color).toBe('rgb(255, 255, 255)');
    expect(getComputedStyle(roles).color).toBe('rgb(255, 255, 255)');

    config.set({ colorScheme: 'light', topbarTheme: 'light' });
    host.style.colorScheme = 'light';
    host.classList.replace('layout-topbar-green', 'layout-topbar-light');
    host.style.setProperty('--text-color', '#212529');
    host.style.setProperty('--text-color-secondary', '#6c757d');
    fixture.detectChanges();
    expect(topbar.classList.contains('topbar-espe-light')).toBeFalse();
    expect(getComputedStyle(name).color).toBe('rgb(33, 37, 41)');
    expect(getComputedStyle(roles).color).toBe('rgb(108, 117, 125)');
  });

  it('does not interpolate identity or logout colors and keeps logout enabled', () => {
    const host: HTMLElement = fixture.nativeElement;
    for (const selector of ['.topbar-profile', '.topbar-profile-roles', '.topbar-profile .pi', '.topbar-logout', '.topbar-logout .pi']) {
      expect(getComputedStyle(host.querySelector(selector)!).transitionProperty).toBe('none');
    }
    expect(host.querySelector('.topbar-logout')?.getAttribute('disabled')).toBeNull();
  });

  it('opens the existing mobile actions and closes them when leaving light mode', () => {
    const host: HTMLElement = fixture.nativeElement;
    const toggle = host.querySelector<HTMLButtonElement>('.topbar-profile-toggle')!;
    expect(toggle.getAttribute('aria-controls')).toBe('topbar-actions');
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    toggle.click();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(state.topbarMenuActive).toBeTrue();

    host.querySelector<HTMLElement>('.layout-topbar-mobile-button')!.click();
    fixture.detectChanges();
    expect(config().colorScheme).toBe('dark');
    expect(state.topbarMenuActive).toBeFalse();
    expect(host.querySelector('.topbar-profile-toggle')).toBeNull();
  });
});
