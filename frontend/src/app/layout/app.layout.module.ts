/**
 * Archivo: app.layout.module.ts.
 * Modulo: certificados.
 * Que hace: estructura visual del host.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { NgModule } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { FormsModule } from '@angular/forms';
import { HttpClientModule } from '@angular/common/http';
import { InputTextModule } from 'primeng/inputtext';
import { SidebarModule } from 'primeng/sidebar';
import { BadgeModule } from 'primeng/badge';
import { AvatarModule } from 'primeng/avatar';
import { RadioButtonModule } from 'primeng/radiobutton';
import { InputSwitchModule } from 'primeng/inputswitch';
import { TooltipModule } from 'primeng/tooltip';
import { RippleModule } from 'primeng/ripple';
import { AppConfigModule } from './config/app.config.module';
import { AppLayoutComponent } from './app.layout.component';
import { AppBreadcrumbComponent } from './app.breadcrumb.component';
import { AppMenuProfileComponent } from './app.menuprofile.component';
import { AppTopbarComponent } from './app.topbar.component';
import { AppRightMenuComponent } from './app.rightmenu.component';
import { AppMenuComponent } from './app.menu.component';
import { AppMenuitemComponent } from './app.menu-item.component';
import { RouterModule } from '@angular/router';
import { AppSidebarComponent } from './app.sidebar.component';
import { AppFooterComponent } from './app.footer.component';
import { MegaMenuModule } from 'primeng/megamenu';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { MenuModule } from 'primeng/menu';
import { StyleClassModule } from 'primeng/styleclass';
import { SpinnerModule } from '../shared/spinner/spinner.module';
import { MessageService, ConfirmationService } from 'primeng/api';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { ToastModule } from 'primeng/toast';
import { NotFoundComponent } from './not-found/not-found.component';
import { SmoothDialogDirective } from '../shared/ui/smooth-dialog.directive';
import { NotificationBellModule } from '../modules/certificados/components/notification-bell/notification-bell.module';

@NgModule({
    declarations: [
        AppLayoutComponent,
        AppBreadcrumbComponent,
        AppMenuProfileComponent,
        AppTopbarComponent,
        AppRightMenuComponent,
        AppMenuComponent,
        AppSidebarComponent,
        AppMenuitemComponent,
        AppFooterComponent,
        NotFoundComponent
    ],
    imports: [
        NotificationBellModule,
        SmoothDialogDirective,
        BrowserModule,
        FormsModule,
        HttpClientModule,
        StyleClassModule,
        InputTextModule,
        SidebarModule,
        BadgeModule,
        AvatarModule,
        RadioButtonModule,
        InputSwitchModule,
        TooltipModule,
        MegaMenuModule,
        RippleModule,
        RouterModule,
        ButtonModule,
        DialogModule,
        MenuModule,
        AppConfigModule,
        SpinnerModule,
        ToastModule,
        ConfirmDialogModule

    ],
    providers: [MessageService, ConfirmationService]
})
export class AppLayoutModule { }
