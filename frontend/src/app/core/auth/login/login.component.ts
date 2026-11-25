/**
 * Archivo: login.component.ts.
 * Modulo: certificados.
 * Que hace: permite iniciar sesion en modo simulado o redirige a WSO2.
 * Descripcion: es una pantalla de desarrollo; en produccion se usa el SSO institucional.
 */
import { Component, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { environment } from 'src/environments/environment';
import { AuthService } from '../../service/auth.service';
import { MOCK_ROLES, UserRole } from '../auth.types';


@Component({
  selector: 'app-login',
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss'],
})
export class LoginComponent implements OnInit {

  readonly roles = MOCK_ROLES;
  selectedRole: UserRole = 'ADMIN';
  readonly isMockMode = environment.authMode === 'mock';

  constructor(
    private readonly authService: AuthService,
    private readonly router: Router,
  ) {
  }

  ngOnInit(): void {
    if (!this.isMockMode) {
      this.authService.login();
      return;
    }

    if (this.authService.isLoggedIn()) {
      this.router.navigate(['/certificados']);
    }
  }

  ingresar(): void {
    this.authService.loginMock(this.selectedRole);
  }
}
