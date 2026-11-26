/**
 * Archivo: certificados-routing.module.ts.
 * Modulo: certificados.
 * Que hace: define las rutas internas del modulo.
 * Descripcion: la ruta raiz del modulo muestra su pagina de bienvenida.
 */
import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { CertificatesWelcomeComponent } from './pages/certificates-welcome/certificates-welcome.component';

const routes: Routes = [
  {
    path: '',
    component: CertificatesWelcomeComponent,
    data: { breadcrumb: 'Certificados' },
  },
];


@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class CertificadosRoutingModule {
}
