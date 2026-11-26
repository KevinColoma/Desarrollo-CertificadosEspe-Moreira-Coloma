/**
 * Archivo: certificates-welcome.component.ts. Modulo: certificados.
 * Muestra el inicio provisional del modulo mientras se habilitan sus funciones.
 */
import { ChangeDetectionStrategy, Component } from '@angular/core';

@Component({
  selector: 'app-certificates-welcome',
  template: `
    <section class="card" aria-labelledby="certificates-welcome-title">
      <h1 id="certificates-welcome-title">Certificados de investigación</h1>
      <p>Bienvenido al módulo de certificados de SIGI · ESPE.</p>
      <p>Las consultas y las solicitudes de certificados se incorporarán en una próxima fase.</p>
    </section>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CertificatesWelcomeComponent {}
