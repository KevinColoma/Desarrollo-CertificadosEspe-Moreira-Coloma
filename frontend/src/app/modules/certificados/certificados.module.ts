/**
 * Archivo: certificados.module.ts.
 * Modulo: certificados.
 * Que hace: declara la funcionalidad del modulo y sus dependencias de UI.
 * Descripcion: se carga de forma diferida desde app-routing.module.ts.
 */
import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ReactiveFormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DialogModule } from 'primeng/dialog';
import { DropdownModule } from 'primeng/dropdown';
import { InputTextModule } from 'primeng/inputtext';
import { InputTextareaModule } from 'primeng/inputtextarea';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { CertificadosRoutingModule } from './certificados-routing.module';
import { CertificateListComponent } from './pages/certificate-list/certificate-list.component';


@NgModule({
  declarations: [
    CertificateListComponent,
  ],
  imports: [
    CommonModule,
    ReactiveFormsModule,
    CertificadosRoutingModule,
    TableModule,
    ButtonModule,
    DialogModule,
    DropdownModule,
    InputTextModule,
    InputTextareaModule,
    TagModule,
    ConfirmDialogModule,
  ],
})
export class CertificadosModule {
}
