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
import { DialogModule } from 'primeng/dialog';
import { DropdownModule } from 'primeng/dropdown';
import { MessageModule } from 'primeng/message';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { CertificadosRoutingModule } from './certificados-routing.module';
import { InternalRequestListComponent } from './components/internal-request-list/internal-request-list.component';
import { ParticipationDetailComponent } from './components/participation-detail/participation-detail.component';
import { ParticipationRequestComponent } from './components/participation-request/participation-request.component';
import { ParticipationPortfolioComponent } from './pages/participation-portfolio/participation-portfolio.component';
import { PortfolioEntryComponent } from './pages/portfolio-entry/portfolio-entry.component';


@NgModule({
  declarations: [
    PortfolioEntryComponent,
    ParticipationPortfolioComponent,
    ParticipationDetailComponent,
    ParticipationRequestComponent,
    InternalRequestListComponent,
  ],
  imports: [
    CertificadosRoutingModule,
    CommonModule,
    ReactiveFormsModule,
    ButtonModule,
    DialogModule,
    DropdownModule,
    MessageModule,
    TableModule,
    TagModule,
  ],
})
export class CertificadosModule {
}
