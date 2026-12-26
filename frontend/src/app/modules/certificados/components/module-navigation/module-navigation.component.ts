/**
 * Archivo: module-navigation.component.ts. Modulo: certificados.
 * Cabecera comun con regreso determinista al padre autorizado, incluso desde URL directa.
 */
import { Component, DestroyRef } from '@angular/core';
import { ActivatedRoute, NavigationEnd, Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { combineLatest, filter, startWith } from 'rxjs';
import { AuthService } from 'src/app/core/service/auth.service';
import { VIEW_ASSIGNED_EXTERNAL_CASES, VIEW_EXTERNAL_CASES, VIEW_OWN_PARTICIPATIONS,
  VIEW_OWN_INTERNAL_REQUESTS, VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE,
  REGISTER_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { CertificateNavigationState } from './navigation-state';

@Component({
  selector: 'app-module-navigation',
  template: `
    @if (target) {
      <nav aria-label="Regreso dentro de Certificados" class="module-back">
        <button pButton type="button" label="Volver" icon="pi pi-arrow-left" class="p-button-text p-button-sm"
          [attr.aria-label]="'Volver a ' + parentLabel" [disabled]="state.busy" (click)="back()"></button>
        <span class="text-sm text-color-secondary">{{ parentLabel }}</span>
      </nav>
    }
    <router-outlet />
  `,
  styles: [`
    :host { display: block; }
    .module-back { display: flex; align-items: center; flex-wrap: wrap; gap: .5rem; margin-bottom: 1rem; }
    .module-back > button { flex-shrink: 0; }
    .module-back > span { line-height: 1.4; }
  `],
})
export class ModuleNavigationComponent {
  target?: string;
  parentLabel = '';
  constructor(route: ActivatedRoute, private readonly router: Router, auth: AuthService,
              destroy: DestroyRef, readonly state: CertificateNavigationState) {
    combineLatest([auth.sessionPermissions$, router.events.pipe(
      filter(event => event instanceof NavigationEnd), startWith(null))])
      .pipe(takeUntilDestroyed(destroy)).subscribe(([session]) => {
        const permissions = auth.isLocalMode() ? session?.permissions ?? [] : [];
        const canEnter = [VIEW_OWN_PARTICIPATIONS, VIEW_OWN_INTERNAL_REQUESTS, VIEW_DIRECTOR_DASHBOARD,
          CONFIRM_EXTERNAL_SIGNATURE, VIEW_ASSIGNED_EXTERNAL_CASES, VIEW_EXTERNAL_CASES, REGISTER_EXTERNAL_CASE]
          .some(permission => permissions.includes(permission));
        const leaf = route.firstChild;
        this.target = undefined;
        if (!canEnter || !leaf?.snapshot?.routeConfig?.path) return;
        const parent = leaf.snapshot.data['parent'] as string | undefined;
        const canViewCases = permissions.includes(VIEW_ASSIGNED_EXTERNAL_CASES) || permissions.includes(VIEW_EXTERNAL_CASES);
        this.target = parent === 'cases' && canViewCases ? '/certificados/casos' : '/certificados';
        this.parentLabel = this.target.endsWith('/casos') ? 'Casos externos' : 'Inicio de Certificados';
      });
  }
  back() { if (this.target && !this.state.busy) void this.router.navigateByUrl(this.target); }
}
