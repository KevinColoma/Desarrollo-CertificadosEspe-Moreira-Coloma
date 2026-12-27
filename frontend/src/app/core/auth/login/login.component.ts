/**
 * Archivo: login.component.ts. Modulo: certificados.
 * Inicia sesion con credenciales locales (USUARIO/BCrypt) o redirige al SSO WSO2 si esta configurado.
 */
import { Component, DestroyRef, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize, from } from 'rxjs';
import { QuickAccessAccount } from '../auth.types';
import { AuthService } from '../../service/auth.service';

@Component({
  selector: 'app-login',
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss'],
})
export class LoginComponent implements OnInit {

  readonly loginForm = new FormGroup({
    username: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^[A-Za-z0-9._-]{1,60}$/)],
    }),
    password: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
  });
  readonly isLocalMode = this.authService.isLocalMode();
  readonly sessionError$ = this.authService.sessionError$;
  checkingSession = true;
  submitting = false;
  loginError = '';
  showPassword = false;
  quickAccounts: QuickAccessAccount[] = [];

  constructor(
    private readonly authService: AuthService,
    private readonly router: Router,
    private readonly destroyRef: DestroyRef,
  ) {
  }

  ngOnInit(): void {
    if (!this.isLocalMode) {
      this.authService.login();
      return;
    }

    this.authService.quickAccessAccounts().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: accounts => this.quickAccounts = accounts,
      error: () => this.quickAccounts = [],
    });
    from(this.authService.whenAuthReady()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((valid) => {
      if (valid) {
        this.openWorkspace();
      } else {
        this.checkingSession = false;
      }
    });
  }

  fillAccount(account: QuickAccessAccount): void {
    this.loginError = '';
    // El acceso rapido solo completa el usuario; la contrasena se escribe manualmente.
    this.loginForm.patchValue({ username: account.username, password: '' });
  }

  ingresar(): void {
    if (!this.isLocalMode || this.checkingSession || this.submitting) {
      return;
    }
    this.loginForm.markAllAsTouched();
    if (this.loginForm.invalid) {
      return;
    }
    const values = this.loginForm.getRawValue();
    this.loginError = '';
    this.submitting = true;
    this.authService.loginLocal(values.username.trim(), values.password).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.submitting = false),
    ).subscribe({
      next: () => this.openWorkspace(),
      error: (error: Error) => this.loginError = error.message,
    });
  }

  private openWorkspace(): void {
    const target = this.authService.isPasswordChangeRequired() ? '/cambiar-clave' : '/certificados';
    void this.router.navigate([target]);
  }
}
