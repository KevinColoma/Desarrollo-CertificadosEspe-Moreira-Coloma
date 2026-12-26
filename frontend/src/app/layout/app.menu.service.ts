/**
 * Archivo: app.menu.service.ts.
 * Modulo: certificados.
 * Que hace: parte del host de desarrollo.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { Injectable } from '@angular/core';
import { Subject } from 'rxjs';
import { MenuChangeEvent } from './api/menuchangeevent';

@Injectable({
    providedIn: 'root'
})
export class MenuService {

    private readonly menuSource = new Subject<MenuChangeEvent>();
    private readonly resetSource = new Subject();

    readonly menuSource$ = this.menuSource.asObservable();
    readonly resetSource$ = this.resetSource.asObservable();

    onMenuStateChange(event: MenuChangeEvent) {
        this.menuSource.next(event);
    }

    reset() {
        this.resetSource.next(true);
    }
}
