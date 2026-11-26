/**
 * Archivo: certificates-welcome.component.spec.ts. Modulo: certificados.
 * Verifica la ruta inicial sin invocar el CRUD anterior.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { CertificatesWelcomeComponent } from './certificates-welcome.component';

describe('CertificatesWelcomeComponent', () => {
  it('opens the module welcome page without querying certificates', async () => {
    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
      providers: [
        provideRouter([{
          path: 'certificados',
          loadChildren: () => import('../../certificados.module').then((module) => module.CertificadosModule),
        }]),
      ],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/certificados', CertificatesWelcomeComponent);
    expect(harness.routeNativeElement?.textContent).toContain('Certificados de investigación');
    TestBed.inject(HttpTestingController).verify();
  });
});
