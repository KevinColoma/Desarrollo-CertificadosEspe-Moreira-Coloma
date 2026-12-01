/**
 * Archivo: app.menu.component.ts.
 * Modulo: certificados.
 * Que hace: construye el menu lateral del host de desarrollo.
 * Descripcion: solo expone la entrada del modulo de certificados.
 */
import { Component } from '@angular/core';
import { map, of } from 'rxjs';
import { VIEW_OWN_PARTICIPATIONS } from '../core/auth/auth.types';
import { AuthService } from '../core/service/auth.service';
import { AppMenuItem } from './models/app-menu-items.model';


@Component({
    selector: 'app-menu',
    templateUrl: './app.menu.component.html',
})
export class AppMenuComponent {

    private readonly portfolioItems: AppMenuItem[] = [{
        label: 'Certificados',
        icon: { type: 'prime', value: 'pi pi-fw pi-verified' },
        items: [{
            label: 'Mi portafolio',
            icon: { type: 'prime', value: 'pi pi-fw pi-file' },
            routerLink: '/certificados',
        }],
    }];

    readonly appMenuItems$ = this.authService.isMockMode()
        ? this.authService.permissions$.pipe(map(permissions =>
            permissions.includes(VIEW_OWN_PARTICIPATIONS) ? this.portfolioItems : []))
        : of([]);

    constructor(private readonly authService: AuthService) {}
}
