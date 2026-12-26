/**
 * Archivo: app.module.ts.
 * Modulo: certificados.
 * Que hace: declara el host de desarrollo y sus dependencias.
 * Descripcion: el negocio se carga de forma diferida desde modules/certificados.
 */
import { NgModule } from '@angular/core';
import { CommonModule, HashLocationStrategy, LocationStrategy } from '@angular/common';
import { HTTP_INTERCEPTORS } from '@angular/common/http';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { BrowserAnimationsModule } from '@angular/platform-browser/animations';
import { OAuthModule, OAuthService } from 'angular-oauth2-oidc';
import { NgxSpinnerModule } from 'ngx-spinner';
import { ButtonModule } from 'primeng/button';
import { CardModule } from 'primeng/card';
import { DropdownModule } from 'primeng/dropdown';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';
import { TooltipModule } from 'primeng/tooltip';
import { AppRoutingModule } from './app-routing.module';
import { AppComponent } from './app.component';
import { LoginComponent } from './core/auth/login/login.component';
import { ChangePasswordComponent } from './core/auth/change-password/change-password.component';
import { ApiInterceptorService } from './core/interceptor/api-interceptor.service';
import { LoadingInterceptor } from './core/interceptor/loading.interceptor';
import { AppLayoutModule } from './layout/app.layout.module';


@NgModule({
  declarations: [
    AppComponent,
    LoginComponent,
    ChangePasswordComponent,
  ],
  imports: [
    BrowserAnimationsModule,
    CommonModule,
    AppRoutingModule,
    AppLayoutModule,
    OAuthModule.forRoot(),
    FormsModule,
    ReactiveFormsModule,
    NgxSpinnerModule,
    InputTextModule,
    ButtonModule,
    MessageModule,
    TooltipModule,
    DropdownModule,
    CardModule,
  ],
  providers: [
    { provide: LocationStrategy, useClass: HashLocationStrategy },
    {
      provide: HTTP_INTERCEPTORS,
      useClass: LoadingInterceptor,
      multi: true,
    },
    {
      provide: HTTP_INTERCEPTORS,
      useClass: ApiInterceptorService,
      multi: true,
    },
    OAuthService,
  ],
  bootstrap: [AppComponent],
})
export class AppModule {
}
