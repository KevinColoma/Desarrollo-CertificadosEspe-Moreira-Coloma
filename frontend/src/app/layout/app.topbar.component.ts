/**
 * Archivo: app.topbar.component.ts.
 * Modulo: certificados.
 * Que hace: barra superior del host.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { Component, ElementRef, ViewChild } from '@angular/core';
import { LayoutService } from './service/app.layout.service';
import { AuthService } from '../core/service/auth.service';

@Component({
    selector: 'app-topbar',
    templateUrl: './app.topbar.component.html'
})
export class AppTopbarComponent {

    @ViewChild('menuButton') menuButton!: ElementRef;
    @ViewChild('mobileMenuButton') mobileMenuButton!: ElementRef;

    constructor(
        public layoutService: LayoutService,
        public el: ElementRef,
        public authService: AuthService,
    ) {}

    activeItem!: number;

    toggleTheme() {
        this.layoutService.toggleColorScheme();
    }

    get mobileTopbarActive(): boolean {
        return this.layoutService.state.topbarMenuActive;
    }

    onMenuButtonClick() {
        this.layoutService.onMenuToggle();
    }

    onMobileTopbarMenuButtonClick() {
        this.layoutService.onTopbarMenuToggle();
    }

    logout() {
        // logout() redirige la pagina completa al logout de WSO2.
        this.authService.logout();
    }
}
