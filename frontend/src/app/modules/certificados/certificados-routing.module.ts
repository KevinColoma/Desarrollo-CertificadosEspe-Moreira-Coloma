/**
 * Archivo: certificados-routing.module.ts. Modulo: certificados.
 * Define las rutas internas del modulo (portafolio, casos, direccion y administracion).
 */
import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { PortfolioEntryComponent } from './pages/portfolio-entry/portfolio-entry.component';
import { ReceptionComponent } from './pages/reception/reception.component';
import { AdministrativeCasesComponent } from './pages/administrative-cases/administrative-cases.component';
import { DirectorDemoComponent } from './pages/director-demo/director-demo.component';
import { AdministrationComponent } from './pages/administration/administration.component';
import { ModuleNavigationComponent } from './components/module-navigation/module-navigation.component';
import { certificateLeaveGuard } from './components/module-navigation/navigation-state';

const pages: Routes = [
  { path: 'dashboard', component: DirectorDemoComponent, data: { breadcrumb: 'Resumen de investigación', mode: 'dashboard' } },
  { path: 'firmas', component: DirectorDemoComponent, data: { breadcrumb: 'Pendientes de firma', mode: 'signatures' } },
  { path: 'casos/:caseId', component: AdministrativeCasesComponent, data: { breadcrumb: 'Detalle del caso', parent: 'cases' } },
  { path: 'casos', component: AdministrativeCasesComponent, data: { breadcrumb: 'Casos externos' } },
  { path: 'recepcion', component: ReceptionComponent, data: { breadcrumb: 'Recepción externa' } },
  { path: 'administracion', component: AdministrationComponent, data: { breadcrumb: 'Administración' } },
  {
    path: '',
    component: PortfolioEntryComponent,
    data: { breadcrumb: 'Inicio' },
  },
];
const routes: Routes = [{
  path: '', component: ModuleNavigationComponent,
  children: pages.map(page => ({ ...page, canDeactivate: [certificateLeaveGuard] })),
}];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class CertificadosRoutingModule {
}
