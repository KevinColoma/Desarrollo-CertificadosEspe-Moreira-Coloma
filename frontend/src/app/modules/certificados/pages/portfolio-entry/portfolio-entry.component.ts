/**
 * Archivo: portfolio-entry.component.ts. Modulo: certificados.
 * Selecciona la vista del portafolio segun el contexto confirmado por el host.
 */
import { ChangeDetectionStrategy, Component, Inject } from '@angular/core';
import { map } from 'rxjs';
import { VIEW_OWN_INTERNAL_REQUESTS, VIEW_OWN_PARTICIPATIONS, VIEW_DIRECTOR_DASHBOARD, VIEW_ASSIGNED_EXTERNAL_CASES,
  VIEW_EXTERNAL_CASES, CONFIRM_EXTERNAL_SIGNATURE, REGISTER_EXTERNAL_CASE } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { AccessFailure } from '../../models/participation-error';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';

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
        @if (demonstration) {
          <p class="text-sm text-color-secondary px-2" role="note">Modo demostración · Documentos no oficiales</p>
        }
        @for (context of [session]; track context.revision) {
          @if (context.canViewRequests && !demonstration) {
            <app-internal-request-list [revision]="context.revision" />
          }
          @if (context.canViewPortfolio) {
            <app-participation-portfolio [session]="context"
              (accessFailure)="handleAccessFailure(context.revision, $event)" />
          } @else if (context.canViewDashboard || context.canSign) {
            <section class="card"><h1>Dirección de investigación</h1><p>Consulta los indicadores o confirma las firmas simuladas pendientes.</p>
              <div class="flex flex-wrap gap-3">
                @if (context.canViewDashboard) { <a pButton routerLink="/certificados/dashboard" label="Resumen de investigación" icon="pi pi-chart-bar"></a> }
                @if (context.canSign) { <a pButton routerLink="/certificados/firmas" label="Pendientes de firma" icon="pi pi-check-square" class="p-button-outlined"></a> }
              </div></section>
          } @else if (context.canViewCases || context.canRegister) {
            <section class="card"><h1>Gestión de solicitudes externas</h1><p>Registra el correo del exdocente y atiende tus casos.</p>
              <div class="flex flex-wrap gap-3">
                @if (context.canRegister) { <a pButton routerLink="/certificados/recepcion" label="Registrar caso externo" icon="pi pi-plus"></a> }
                @if (context.canViewCases) { <a pButton routerLink="/certificados/casos" [label]="context.canViewAllCases ? 'Casos externos' : 'Mis casos asignados'" icon="pi pi-inbox" class="p-button-outlined"></a> }
              </div></section>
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
    canViewDashboard: context.permissions.includes(VIEW_DIRECTOR_DASHBOARD),
    canViewCases: context.permissions.includes(VIEW_ASSIGNED_EXTERNAL_CASES) || context.permissions.includes(VIEW_EXTERNAL_CASES),
    canViewAllCases: context.permissions.includes(VIEW_EXTERNAL_CASES),
    canSign: context.permissions.includes(CONFIRM_EXTERNAL_SIGNATURE),
    canRegister: context.permissions.includes(REGISTER_EXTERNAL_CASE),
  })));

  constructor(private readonly auth: AuthService,
              @Inject(TECHNICAL_PDF_PREVIEW) readonly demonstration: boolean) {}

  handleAccessFailure(revision: number, status: AccessFailure): void {
    if (status === 401) {
      this.auth.expireMockSession(revision);
    } else {
      this.auth.revokeMockPermission(revision, VIEW_OWN_PARTICIPATIONS);
    }
  }
}
