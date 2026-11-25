/**
 * Archivo: certificados-routing.module.ts.
 * Modulo: certificados.
 * Que hace: define las rutas internas del modulo.
 * Descripcion: la ruta raiz del modulo muestra la gestion de certificados.
 */
import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { CertificateListComponent } from './pages/certificate-list/certificate-list.component';

const routes: Routes = [
  {
    path: '',
    component: CertificateListComponent,
    data: { breadcrumb: 'Certificados' },
  },
];


@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class CertificadosRoutingModule {
}
