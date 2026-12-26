/**
 * Archivo: not-found.component.ts.
 * Modulo: certificados.
 * Que hace: pagina de recurso no encontrado.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { Component } from '@angular/core';
import { Router } from '@angular/router';

@Component({
  selector: 'app-not-found',
  templateUrl: './not-found.component.html',
  styleUrl: './not-found.component.scss'
})
export class NotFoundComponent {
  constructor(private readonly router: Router) { }

  goHome() {
    void this.router.navigate(['/']);
  }

}
