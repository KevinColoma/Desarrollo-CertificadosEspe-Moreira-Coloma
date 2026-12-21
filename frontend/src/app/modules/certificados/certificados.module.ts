/**
 * Archivo: certificados.module.ts.
 * Modulo: certificados.
 * Que hace: declara la funcionalidad del modulo y sus dependencias de UI.
 * Descripcion: se carga de forma diferida desde app-routing.module.ts.
 */
import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { CheckboxModule } from 'primeng/checkbox';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { DropdownModule } from 'primeng/dropdown';
import { MessageModule } from 'primeng/message';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { CertificadosRoutingModule } from './certificados-routing.module';
import { InternalRequestListComponent } from './components/internal-request-list/internal-request-list.component';
import { InternalRequestDetailComponent } from './components/internal-request-detail/internal-request-detail.component';
import { TechnicalPdfPreviewComponent } from './components/technical-pdf-preview/technical-pdf-preview.component';
import { ParticipationDetailComponent } from './components/participation-detail/participation-detail.component';
import { ParticipationRequestComponent } from './components/participation-request/participation-request.component';
import { ParticipationPortfolioComponent } from './pages/participation-portfolio/participation-portfolio.component';
import { PortfolioEntryComponent } from './pages/portfolio-entry/portfolio-entry.component';
import { ReceptionComponent } from './pages/reception/reception.component';
import { AdministrativeCasesComponent } from './pages/administrative-cases/administrative-cases.component';
import { ExternalRequestReviewComponent } from './components/external-request-review/external-request-review.component';
import { ExternalClarificationComponent } from './components/external-clarification/external-clarification.component';
import { GroupedCertificateComponent } from './components/grouped-certificate/grouped-certificate.component';
import { DirectorDemoComponent } from './pages/director-demo/director-demo.component';
import { SmoothDialogDirective } from 'src/app/shared/ui/smooth-dialog.directive';
import { ModuleNavigationComponent } from './components/module-navigation/module-navigation.component';
import { NavigationStateDirective } from './components/module-navigation/navigation-state';


@NgModule({
  declarations: [
    ModuleNavigationComponent,
    NavigationStateDirective,
    DirectorDemoComponent,
    GroupedCertificateComponent,
    PortfolioEntryComponent,
    ReceptionComponent,
    AdministrativeCasesComponent,
    ExternalRequestReviewComponent,
    ExternalClarificationComponent,
    ParticipationPortfolioComponent,
    ParticipationDetailComponent,
    ParticipationRequestComponent,
    InternalRequestListComponent,
    InternalRequestDetailComponent,
    TechnicalPdfPreviewComponent,
  ],
  imports: [
    SmoothDialogDirective,
    FormsModule,
    CheckboxModule,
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
