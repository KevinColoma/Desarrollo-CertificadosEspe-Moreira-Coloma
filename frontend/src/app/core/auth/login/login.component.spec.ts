/**
 * Archivo: login.component.spec.ts. Modulo: certificados.
 * Comprueba la seleccion ficticia, el inicio explicito y los errores visibles.
 */
import { CommonModule } from '@angular/common';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Router } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { CardModule } from 'primeng/card';
import { Dropdown, DropdownModule } from 'primeng/dropdown';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../service/auth.service';
import { LoginComponent } from './login.component';

describe('LoginComponent', () => {
  let fixture: ComponentFixture<LoginComponent>;
  let auth: jasmine.SpyObj<AuthService>;
  let router: jasmine.SpyObj<Router>;

  beforeEach(async () => {
    auth = jasmine.createSpyObj<AuthService>('AuthService',
      ['isMockMode', 'whenAuthReady', 'loginMock', 'login'], { sessionError$: of('') });
    auth.isMockMode.and.returnValue(true);
    auth.whenAuthReady.and.resolveTo(false);
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    router.navigate.and.resolveTo(true);
    await TestBed.configureTestingModule({
      declarations: [LoginComponent],
      imports: [CommonModule, NoopAnimationsModule, ReactiveFormsModule, ButtonModule, CardModule, DropdownModule],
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

  it('shows only the five approved identities and does not select one automatically', () => {
    const dropdown: Dropdown = fixture.debugElement.query(By.directive(Dropdown)).componentInstance;
    expect(dropdown.options).toEqual([
      { alias: 'docente-carlos', label: 'Carlos Andrade Demo' },
      { alias: 'docente-lucia', label: 'Lucía Méndez Demo' },
      { alias: 'analista-paula', label: 'Paula Analista Demo' },
      { alias: 'analista-marco', label: 'Marco Analista Demo' },
      { alias: 'director-fernando', label: 'Fernando Director Demo' },
    ]);
    expect(fixture.componentInstance.loginForm.controls.alias.value).toBeNull();
    expect(fixture.nativeElement.querySelector('button[type="submit"]').disabled).toBeTrue();
    expect(auth.loginMock).not.toHaveBeenCalled();
  });

  it('sends only the selected alias and navigates after authentication', () => {
    auth.loginMock.and.returnValue(of(void 0));
    fixture.componentInstance.loginForm.controls.alias.setValue('analista-paula');
    fixture.detectChanges();
    fixture.nativeElement.querySelector('button[type="submit"]').click();
    expect(auth.loginMock).toHaveBeenCalledOnceWith('analista-paula');
    expect(router.navigate).toHaveBeenCalledWith(['/certificados']);
  });

  it('shows a login error without navigating away', () => {
    auth.loginMock.and.returnValue(throwError(() => new Error('El alias no está permitido.')));
    fixture.componentInstance.loginForm.controls.alias.setValue('docente-lucia');
    fixture.componentInstance.ingresar();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('no está permitido');
    expect(router.navigate).not.toHaveBeenCalled();
  });
});
