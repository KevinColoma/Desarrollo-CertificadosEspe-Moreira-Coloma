/**
 * Archivo: certificados-routing.module.ts.
 * Modulo: certificados.
 * Que hace: define las rutas internas del modulo.
 * Descripcion: la ruta raiz habilita el portafolio segun el contexto de sesion.
 */
import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { PortfolioEntryComponent } from './pages/portfolio-entry/portfolio-entry.component';

const routes: Routes = [
  {
    path: '',
    component: PortfolioEntryComponent,
    data: { breadcrumb: 'Mi portafolio' },
  },
];


@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class CertificadosRoutingModule {
}
