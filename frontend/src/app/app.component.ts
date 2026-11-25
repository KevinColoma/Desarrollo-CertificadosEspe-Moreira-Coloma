/**
 * Archivo: app.component.ts.
 * Modulo: certificados.
 * Que hace: inicializa la configuracion global de la aplicacion.
 * Descripcion: arranca el flujo WSO2 solo cuando el modo de autenticacion es real.
 */
import { Component, OnInit } from '@angular/core';
import { PrimeNGConfig } from 'primeng/api';
import { AuthService } from './core/service/auth.service';


@Component({
  selector: 'app-root',
  templateUrl: './app.component.html',
})
export class AppComponent implements OnInit {

  constructor(
    private readonly primengConfig: PrimeNGConfig,
    private readonly authService: AuthService,
  ) {
  }

  ngOnInit(): void {
    this.primengConfig.ripple = true;

    this.primengConfig.setTranslation({
      startsWith: 'Empieza con',
      contains: 'Contiene',
      notContains: 'No contiene',
      endsWith: 'Termina con',
      equals: 'Igual',
      notEquals: 'No es igual',
      noFilter: 'Sin filtro',
      lt: 'Menor que',
      lte: 'Menor o igual que',
      gt: 'Mayor que',
      gte: 'Mayor o igual que',
      dateIs: 'Fecha es',
      dateIsNot: 'Fecha no es',
      dateBefore: 'Fecha antes de',
      dateAfter: 'Fecha después de',
      clear: 'Limpiar',
      apply: 'Aplicar',
      matchAll: 'Coincidir todo',
      matchAny: 'Coincidir alguno',
      addRule: 'Agregar regla',
      removeRule: 'Eliminar regla',
      emptyMessage: 'No hay registros',
      emptyFilterMessage: 'No se encontraron resultados',
    });

    if (this.authService.isLoggedIn()) {
      this.authService.initUserContext$().subscribe();
    }
  }
}
