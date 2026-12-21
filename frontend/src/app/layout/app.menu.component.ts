/**
 * Archivo: app.menu.component.ts.
 * Modulo: certificados.
 * Que hace: construye el menu lateral del host de desarrollo.
 * Descripcion: solo expone la entrada del modulo de certificados.
 */
import { Component } from '@angular/core';
import { map, of } from 'rxjs';
import { REGISTER_EXTERNAL_CASE, VIEW_OWN_PARTICIPATIONS, VIEW_EXTERNAL_CASES, VIEW_ASSIGNED_EXTERNAL_CASES,
    VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE } from '../core/auth/auth.types';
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
        ? this.authService.permissions$.pipe(map(permissions => [
            ...(permissions.includes(VIEW_OWN_PARTICIPATIONS) ? this.portfolioItems : []),
            ...(permissions.includes(VIEW_EXTERNAL_CASES) || permissions.includes(VIEW_ASSIGNED_EXTERNAL_CASES) ? [{
                label: 'Certificados', icon: { type: 'prime' as const, value: 'pi pi-fw pi-verified' },
                items: [
                    ...(permissions.includes(REGISTER_EXTERNAL_CASE) ? [{
                        label: 'Registrar caso externo', icon: { type: 'prime' as const, value: 'pi pi-fw pi-plus' },
                        routerLink: '/certificados/recepcion',
                    }] : []),
                    { label: permissions.includes(VIEW_EXTERNAL_CASES) ? 'Casos externos' : 'Mis casos asignados',
                    icon: { type: 'prime' as const, value: 'pi pi-fw pi-inbox' }, routerLink: '/certificados/casos' }],
            }] : []),
            ...(permissions.includes(VIEW_DIRECTOR_DASHBOARD) || permissions.includes(CONFIRM_EXTERNAL_SIGNATURE) ? [{
                label: 'Dirección', icon: { type: 'prime' as const, value: 'pi pi-fw pi-briefcase' },
                items: [
                    ...(permissions.includes(VIEW_DIRECTOR_DASHBOARD) ? [{
                        label: 'Resumen de investigación', icon: { type: 'prime' as const, value: 'pi pi-fw pi-chart-bar' },
                        routerLink: '/certificados/dashboard',
                    }] : []),
                    ...(permissions.includes(CONFIRM_EXTERNAL_SIGNATURE) ? [{
                        label: 'Pendientes de firma', icon: { type: 'prime' as const, value: 'pi pi-fw pi-check-square' },
                        routerLink: '/certificados/firmas',
                    }] : []),
                ],
            }] : []),
        ]))
        : of([]);

    constructor(private readonly authService: AuthService) {}
}
