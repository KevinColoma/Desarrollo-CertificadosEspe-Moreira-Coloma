/**
 * Archivo: certificados.module.ts.
 * Modulo: certificados.
 * Que hace: declara la funcionalidad del modulo y sus dependencias de UI.
 * Descripcion: se carga de forma diferida desde app-routing.module.ts.
 */
import { NgModule } from '@angular/core';
import { CertificadosRoutingModule } from './certificados-routing.module';
import { CertificatesWelcomeComponent } from './pages/certificates-welcome/certificates-welcome.component';


@NgModule({
  declarations: [
    CertificatesWelcomeComponent,
  ],
  imports: [
    CertificadosRoutingModule,
  ],
})
export class CertificadosModule {
}
