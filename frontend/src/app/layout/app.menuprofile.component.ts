/**
 * Archivo: app.menuprofile.component.ts.
 * Modulo: certificados.
 * Que hace: perfil del usuario en el menu.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { Component, ElementRef } from '@angular/core';
import { Router } from '@angular/router';
import { trigger, transition, style, animate } from '@angular/animations';
import { LayoutService } from './service/app.layout.service';
import { AuthService } from '../core/service/auth.service';
import { Observable } from 'rxjs';
import { UserProfile } from '../core/auth/auth.types';
@Component({
    selector: 'app-menu-profile',
    templateUrl: './app.menuprofile.component.html',
    animations: [
        trigger('menu', [
            transition('void => inline', [
                style({ height: 0 }),
                animate(
                    '400ms cubic-bezier(0.86, 0, 0.07, 1)',
                    style({ opacity: 1, height: '*' })
                ),
            ]),
            transition('inline => void', [
                animate(
                    '400ms cubic-bezier(0.86, 0, 0.07, 1)',
                    style({ opacity: 0, height: '0' })
                ),
            ]),
            transition('void => overlay', [
                style({ opacity: 0, transform: 'scaleY(0.8)' }),
                animate('.12s cubic-bezier(0, 0, 0.2, 1)'),
            ]),
            transition('overlay => void', [
                animate('.1s linear', style({ opacity: 0 })),
            ]),
        ]),
    ],
})
export class AppMenuProfileComponent {
    globalUser$: Observable<UserProfile | null>;
    profileDialogVisible = false;
    constructor(
        public layoutService: LayoutService,
        public el: ElementRef,
        public authService: AuthService,
        private readonly router: Router
    ) {
        this.globalUser$ = this.authService.globalUser$;
    }

    changePassword(): void {
        this.layoutService.state.menuProfileActive = false;
        void this.router.navigate(['/cambiar-clave']);
    }

    toggleMenu() {
        this.layoutService.onMenuProfileToggle();
    }

    openProfile(): void {
        this.profileDialogVisible = true;
        this.layoutService.state.menuProfileActive = false;
    }

    get isHorizontal() {
        return (
            this.layoutService.isHorizontal() && this.layoutService.isDesktop()
        );
    }

    get menuProfileActive(): boolean {
        return this.layoutService.state.menuProfileActive;
    }

    get menuProfilePosition(): string {
        return this.layoutService.config().menuProfilePosition;
    }

    get isTooltipDisabled(): boolean {
        return !this.layoutService.isSlim();
    }
    logout() {
        this.authService.logout();
    }
}
