/**
 * Archivo: login.component.ts.
 * Modulo: certificados.
 * Que hace: permite iniciar sesion en modo simulado o redirige a WSO2.
 * Descripcion: es una pantalla de desarrollo; en produccion se usa el SSO institucional.
 */
import { Component, DestroyRef, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize, from } from 'rxjs';
import { AuthService } from '../../service/auth.service';
import { MOCK_IDENTITIES } from '../mock-identities';


@Component({
  selector: 'app-login',
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss'],
})
export class LoginComponent implements OnInit {

  readonly identities = MOCK_IDENTITIES;
  readonly loginForm = new FormGroup({
    alias: new FormControl<string | null>(null, Validators.required),
  });
  readonly isMockMode = this.authService.isMockMode();
  readonly sessionError$ = this.authService.sessionError$;
  checkingSession = true;
  submitting = false;
  loginError = '';

  constructor(
    private readonly authService: AuthService,
    private readonly router: Router,
    private readonly destroyRef: DestroyRef,
  ) {
  }

  ngOnInit(): void {
    if (!this.isMockMode) {
      this.authService.login();
      return;
    }

    from(this.authService.whenAuthReady()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((valid) => {
      if (valid) {
        void this.router.navigate(['/certificados']);
      } else {
        this.checkingSession = false;
      }
    });
  }

  ingresar(): void {
    const alias = this.loginForm.controls.alias.value;
    if (!this.isMockMode || !alias || this.checkingSession || this.submitting) {
      return;
    }

    this.loginError = '';
    this.submitting = true;
    this.authService.loginMock(alias).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.submitting = false),
    ).subscribe({
      next: () => void this.router.navigate(['/certificados']),
      error: (error: Error) => this.loginError = error.message,
    });
  }
}
