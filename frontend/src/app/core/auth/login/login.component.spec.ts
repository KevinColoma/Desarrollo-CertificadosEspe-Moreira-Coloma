/**
 * Archivo: login.component.spec.ts. Modulo: certificados.
 * Comprueba el formulario de credenciales locales, la navegacion y los errores visibles.
 */
import { CommonModule } from '@angular/common';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { CardModule } from 'primeng/card';
import { InputTextModule } from 'primeng/inputtext';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../service/auth.service';
import { LoginComponent } from './login.component';

describe('LoginComponent', () => {
  let fixture: ComponentFixture<LoginComponent>;
  let auth: jasmine.SpyObj<AuthService>;
  let router: jasmine.SpyObj<Router>;

  beforeEach(async () => {
    auth = jasmine.createSpyObj<AuthService>('AuthService',
      ['isLocalMode', 'whenAuthReady', 'loginLocal', 'login', 'isPasswordChangeRequired', 'quickAccessAccounts'],
      { sessionError$: of('') });
    auth.isLocalMode.and.returnValue(true);
    auth.whenAuthReady.and.resolveTo(false);
    auth.isPasswordChangeRequired.and.returnValue(false);
    auth.quickAccessAccounts.and.returnValue(of([]));
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    router.navigate.and.resolveTo(true);
    await TestBed.configureTestingModule({
      declarations: [LoginComponent],
      imports: [CommonModule, NoopAnimationsModule, ReactiveFormsModule, ButtonModule, CardModule, InputTextModule],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  });

  it('shows username and password fields with a disabled submit until complete', () => {
    expect(fixture.nativeElement.querySelector('input[formControlName="username"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('input[formControlName="password"]')).toBeTruthy();
    const submit = fixture.nativeElement.querySelector('button[type="submit"]') as HTMLButtonElement;
    expect(submit.disabled).toBeTrue();
    expect(auth.loginLocal).not.toHaveBeenCalled();
  });

  it('sends the credentials and navigates to the module after authentication', () => {
    auth.loginLocal.and.returnValue(of(void 0));
    fixture.componentInstance.loginForm.setValue({ username: 'carlos.andrade', password: 'Demo123*' });
    fixture.detectChanges();
    fixture.nativeElement.querySelector('button[type="submit"]').click();
    expect(auth.loginLocal).toHaveBeenCalledOnceWith('carlos.andrade', 'Demo123*');
    expect(router.navigate).toHaveBeenCalledWith(['/certificados']);
  });

  it('redirects to the password change screen when the account requires it', () => {
    auth.loginLocal.and.returnValue(of(void 0));
    auth.isPasswordChangeRequired.and.returnValue(true);
    fixture.componentInstance.loginForm.setValue({ username: 'admin', password: 'Cambiar123*' });
    fixture.componentInstance.ingresar();
    expect(router.navigate).toHaveBeenCalledWith(['/cambiar-clave']);
  });

  it('toggles password visibility with the eye button', () => {
    const password = fixture.nativeElement.querySelector('#password') as HTMLInputElement;
    const toggle = fixture.nativeElement.querySelector('.password-toggle') as HTMLButtonElement;
    expect(password.type).toBe('password');
    expect(toggle.getAttribute('aria-label')).toBe('Mostrar contraseña');
    toggle.click();
    fixture.detectChanges();
    expect(password.type).toBe('text');
    expect(toggle.getAttribute('aria-label')).toBe('Ocultar contraseña');
    toggle.click();
    fixture.detectChanges();
    expect(password.type).toBe('password');
  });

  it('fills only the username from a quick access account', () => {
    const component = fixture.componentInstance;
    component.quickAccounts = [{
      username: 'carlos.andrade', displayName: 'Carlos Alberto Andrade Vega', role: 'DOCENTE',
      roleLabel: 'Docente',
    }];
    component.loginForm.controls.password.setValue('Anterior123*');
    fixture.detectChanges();
    const option = fixture.nativeElement.querySelector('.quick-account') as HTMLButtonElement;
    expect(option).toBeTruthy();
    option.click();
    expect(component.loginForm.getRawValue()).toEqual({ username: 'carlos.andrade', password: '' });
    expect(component.loginForm.valid).toBeFalse();
  });

  it('shows a login error without navigating away', () => {
    auth.loginLocal.and.returnValue(throwError(() => new Error('Usuario o contraseña incorrectos.')));
    fixture.componentInstance.loginForm.setValue({ username: 'carlos.andrade', password: 'mala' });
    fixture.componentInstance.ingresar();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('Usuario o contraseña incorrectos');
    expect(router.navigate).not.toHaveBeenCalled();
  });
});
