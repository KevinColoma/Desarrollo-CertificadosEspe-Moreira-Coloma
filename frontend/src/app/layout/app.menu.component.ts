/**
 * Archivo: app.menu.component.ts.
 * Modulo: certificados.
 * Que hace: construye el menu lateral del host de desarrollo.
 * Descripcion: solo expone la entrada del modulo de certificados.
 */
import { Component, OnDestroy, OnInit } from '@angular/core';
import { Subscription } from 'rxjs';
import { AuthService } from '../core/service/auth.service';
import { AppMenuItem } from './models/app-menu-items.model';


@Component({
    selector: 'app-menu',
    templateUrl: './app.menu.component.html',
})
export class AppMenuComponent implements OnInit, OnDestroy {

    appMenuItems: AppMenuItem[] = [];
    private subscription?: Subscription;

    constructor(public authService: AuthService) {
    }

    ngOnDestroy(): void {
        this.subscription?.unsubscribe();
    }

    ngOnInit(): void {
        this.buildMenu();
        this.subscription = this.authService.roles$.subscribe(() => this.buildMenu());
    }

    private buildMenu(): void {
        this.appMenuItems = [
            {
                label: 'Certificados',
                icon: { type: 'prime', value: 'pi pi-fw pi-verified' },
                items: [
                    {
                        label: 'Gestión de certificados',
                        icon: { type: 'prime', value: 'pi pi-fw pi-file' },
                        routerLink: 'certificados',
                    },
                ],
            },
        ];
    }
}
