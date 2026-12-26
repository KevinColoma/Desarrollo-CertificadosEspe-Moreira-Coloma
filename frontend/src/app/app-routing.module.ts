/**
 * Archivo: app-routing.module.ts. Modulo: certificados.
 * Registra login, cambio de clave y la carga diferida del modulo de negocio.
 */
import { NgModule } from '@angular/core';
import { ExtraOptions, RouterModule, Routes } from '@angular/router';
import { LoginComponent } from './core/auth/login/login.component';
import { ChangePasswordComponent } from './core/auth/change-password/change-password.component';
import { authGuard } from './core/guards/auth.guard';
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
    canActivate: [authGuard],
    children: [
      {
        path: '',
        redirectTo: 'certificados',
        pathMatch: 'full',
      },
      {
        path: 'cambiar-clave',
        component: ChangePasswordComponent,
        data: { breadcrumb: 'Cambiar contraseña' },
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
