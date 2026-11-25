/**
 * Archivo: app-routing.module.ts.
 * Modulo: certificados.
 * Que hace: registra la pantalla de login y carga el modulo de negocio.
 * Descripcion: la raiz solo usa lazy loading; las rutas internas viven en el modulo.
 */
import { NgModule } from '@angular/core';
import { ExtraOptions, RouterModule, Routes } from '@angular/router';
import { LoginComponent } from './core/auth/login/login.component';
import { AuthGuard } from './core/guards/auth.guard';
import { AppLayoutComponent } from './layout/app.layout.component';
import { NotFoundComponent } from './layout/not-found/not-found.component';

const routerOptions: ExtraOptions = {
  anchorScrolling: 'enabled',
};

const routes: Routes = [
  {
    path: 'login',
    component: LoginComponent,
  },
  {
    path: '',
    component: AppLayoutComponent,
    canActivate: [AuthGuard],
    children: [
      {
        path: '',
        redirectTo: 'certificados',
        pathMatch: 'full',
      },
      {
        path: 'certificados',
        data: { breadcrumb: 'Certificados' },
        loadChildren: () =>
          import('./modules/certificados/certificados.module').then(
            (module) => module.CertificadosModule
          ),
      },
      {
        path: 'notFound',
        component: NotFoundComponent,
        data: { breadcrumb: 'No encontrado' },
      },
      {
        path: '**',
        redirectTo: 'notFound',
      },
    ],
  },
];


@NgModule({
  imports: [RouterModule.forRoot(routes, routerOptions)],
  exports: [RouterModule],
})
export class AppRoutingModule {
}
