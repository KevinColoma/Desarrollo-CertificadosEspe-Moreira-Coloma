/**
 * Archivo: portfolio-entry.component.ts. Modulo: certificados.
 * Selecciona la vista del portafolio segun el contexto confirmado por el host.
 */
import { ChangeDetectionStrategy, Component } from '@angular/core';
import { map } from 'rxjs';
import { VIEW_OWN_INTERNAL_REQUESTS, VIEW_OWN_PARTICIPATIONS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { AccessFailure } from '../../models/participation-error';

@Component({
  selector: 'app-portfolio-entry',
  template: `
    @if (!isMockMode) {
      <section class="card">
        <h1>Mi portafolio</h1>
        <p>El portafolio de investigación no está disponible en este entorno.</p>
      </section>
    } @else {
      @if (session$ | async; as session) {
        @for (context of [session]; track context.revision) {
          @if (context.canViewRequests) {
            <app-internal-request-list [revision]="context.revision" />
          }
          @if (context.canViewPortfolio) {
            <app-participation-portfolio [session]="context"
              (accessFailure)="handleAccessFailure(context.revision, $event)" />
          } @else if (!context.canViewRequests) {
            <section class="card" aria-labelledby="portfolio-denied-title">
              <h1 id="portfolio-denied-title">Acceso no autorizado</h1>
              <p>No tienes permiso para consultar el portafolio de investigación.</p>
            </section>
          }
        }
      } @else {
        <p class="card" role="status">Verificando el acceso al portafolio…</p>
      }
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PortfolioEntryComponent {
  readonly isMockMode = this.auth.isMockMode();
  readonly session$ = this.auth.sessionPermissions$.pipe(map(context => context && ({
    ...context,
    canViewPortfolio: context.permissions.includes(VIEW_OWN_PARTICIPATIONS),
    canViewRequests: context.permissions.includes(VIEW_OWN_INTERNAL_REQUESTS),
  })));

  constructor(private readonly auth: AuthService) {}

  handleAccessFailure(revision: number, status: AccessFailure): void {
    if (status === 401) {
      this.auth.expireMockSession(revision);
    } else {
      this.auth.revokeMockPermission(revision, VIEW_OWN_PARTICIPATIONS);
    }
  }
}
