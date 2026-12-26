/**
 * Archivo: change-password.component.ts. Modulo: certificados.
 * Permite cambiar la contrasena local; obligatorio en el primer acceso del administrador inicial.
 */
import { Component, DestroyRef } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../service/auth.service';

@Component({
  selector: 'app-change-password',
  templateUrl: './change-password.component.html',
  styleUrls: ['./change-password.component.scss'],
})
export class ChangePasswordComponent {

  readonly passwordForm = new FormGroup({
    currentPassword: new FormControl<string>('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(100)] }),
    newPassword: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(8), Validators.maxLength(100)],
    }),
    confirmPassword: new FormControl<string>('', { nonNullable: true, validators: [Validators.required] }),
  });
  readonly mustChangePassword$ = this.authService.mustChangePassword$;
  submitting = false;
  errorMessage = '';
  done = false;
  showCurrent = false;
  showNew = false;
  showConfirm = false;

  constructor(
    private readonly authService: AuthService,
    private readonly router: Router,
    private readonly destroyRef: DestroyRef,
  ) {
  }

  submit(): void {
    if (this.submitting) {
      return;
    }
    this.passwordForm.markAllAsTouched();
    const values = this.passwordForm.getRawValue();
    if (this.passwordForm.invalid
      || values.newPassword !== values.confirmPassword
      || values.newPassword === values.currentPassword) {
      this.errorMessage = values.newPassword !== values.confirmPassword
        ? 'La confirmación no coincide con la nueva contraseña.'
        : 'La nueva contraseña debe ser diferente de la actual.';
      return;
    }
    this.errorMessage = '';
    this.submitting = true;
    this.authService.changePassword(values.currentPassword, values.newPassword).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.submitting = false),
    ).subscribe({
      next: () => {
        this.done = true;
        void this.router.navigate(['/certificados']);
      },
      error: (error: Error) => this.errorMessage = error.message,
    });
  }

  logout(): void {
    this.authService.logout();
  }
}
