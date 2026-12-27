/**
 * Archivo: grouped-selection.component.spec.ts. Modulo: certificados.
 * Pruebas focalizadas de seleccion en el portafolio H2 y ausencia de solicitud redundante.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ChangeDetectorRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { By } from '@angular/platform-browser';
import { NgModel } from '@angular/forms';
import { BehaviorSubject } from 'rxjs';
import { GENERATE_OWN_GROUPED_CERTIFICATE, SessionPermissions, VIEW_OWN_PARTICIPATIONS, VIEW_OWN_INTERNAL_REQUESTS } from 'src/app/core/auth/auth.types';
import { AuthService } from 'src/app/core/service/auth.service';
import { CertificadosModule } from '../../certificados.module';
import { ParticipationSummaryResponseDTO } from '../../interfaces/participation-api.interface';
import { TECHNICAL_PDF_PREVIEW } from '../../models/technical-pdf-feature';
import { ParticipationPortfolioComponent } from './participation-portfolio.component';
import { PortfolioEntryComponent } from '../portfolio-entry/portfolio-entry.component';

describe('Grouped selection in the synthetic portfolio', () => {
  const row: ParticipationSummaryResponseDTO = { participationId: 8111, category: 'PROYECTO',
    name: 'Proyecto cerrado', participationStatus: 'REGISTRADA', directProjectStatus: 'CERRADO',
    functions: ['Coordinador'], startDate: null, endDate: null };
  const book: ParticipationSummaryResponseDTO = { ...row, participationId: 8104, category: 'LIBRO',
    name: 'Libro sin proyecto', directProjectStatus: null };
  let http: HttpTestingController;
  const permissions = [GENERATE_OWN_GROUPED_CERTIFICATE, VIEW_OWN_PARTICIPATIONS, VIEW_OWN_INTERNAL_REQUESTS];
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [
        { provide: TECHNICAL_PDF_PREVIEW, useValue: true },
        { provide: AuthService, useValue: { isLocalMode: () => true, hasPermission: () => true,
          sessionPermissions$: new BehaviorSubject<SessionPermissions>({ revision: 1, permissions }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  function respond() {
    http.expectOne(req => req.url.endsWith('/me/participations')).flush({
      items: [row, book], page: 0, size: 20, totalElements: 2, totalPages: 1,
    });
  }

  it('selects projects and activities without duplicates and preserves selection across filters', () => {
    const fixture = TestBed.createComponent(ParticipationPortfolioComponent);
    fixture.componentRef.setInput('session', { revision: 1, permissions });
    fixture.detectChanges(); respond(); fixture.detectChanges();
    const component = fixture.componentInstance;
    expect(fixture.nativeElement.querySelectorAll('p-checkbox').length).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('Estado del proyecto: CERRADO');
    component.toggleSelection(row, true);
    component.toggleSelection(book, true);
    component.toggleSelection(row, true);
    expect([...component.selectedIds].sort()).toEqual([8104, 8111]);
    component.filters.controls.category.setValue('LIBRO');
    respond(); fixture.detectChanges();
    expect(component.selectedIds.length).toBe(2);
    component.generating = true;
    component.toggleSelection(book, false);
    expect(component.selectedIds.length).toBe(2);
    component.generating = false;
    fixture.componentRef.setInput('session', { revision: 2, permissions });
    fixture.detectChanges();
    expect(component.selectedIds).toEqual([]);
    fixture.destroy();
  });

  it('shows Mis certificados and opens the selection modal in the teacher journey', () => {
    const fixture = TestBed.createComponent(PortfolioEntryComponent);
    fixture.detectChanges(); respond(); fixture.detectChanges();
    http.expectOne(req => req.url === '/api/v1.0/private/me/certificates')
      .flush({ items: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-my-certificates')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Mis certificados');
    expect(fixture.nativeElement.textContent).toContain('Selección para certificado (0)');
    expect(fixture.nativeElement.textContent).not.toContain('Solicitar certificado');
    expect(fixture.nativeElement.textContent).not.toContain('Solicitud N.º');
    const portfolio = fixture.debugElement.query(By.directive(ParticipationPortfolioComponent))
      .componentInstance as ParticipationPortfolioComponent;
    const trigger = Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>)
      .find(button => button.textContent?.includes('Selección para certificado'));
    expect(trigger).toBeDefined();
    trigger!.click();
    fixture.detectChanges();
    const modalText = fixture.nativeElement.textContent + document.body.textContent;
    expect(portfolio.selectionVisible).toBeTrue();
    expect(modalText).toContain('participación(es) seleccionada(s)');
    portfolio.toggleSelection(row, true);
    fixture.debugElement.query(By.directive(ParticipationPortfolioComponent)).injector
      .get(ChangeDetectorRef).markForCheck();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Selección para certificado (1)');
    expect(document.body.textContent).toContain('Selección para certificado (1)');
    portfolio.closeSelection();
    expect(portfolio.selectionVisible).toBeFalse();
    fixture.destroy();
    http.expectNone(req => req.url.includes('/certificate-requests'));
  });

  it('does not allow selection without the generation permission', () => {
    const fixture = TestBed.createComponent(ParticipationPortfolioComponent);
    fixture.componentRef.setInput('session', { revision: 1, permissions: [VIEW_OWN_PARTICIPATIONS] });
    fixture.detectChanges(); respond(); fixture.detectChanges();
    fixture.componentInstance.toggleSelection(row, true);
    expect(fixture.componentInstance.selectedIds).toEqual([]);
    expect(fixture.nativeElement.querySelector('p-checkbox')).toBeNull();
    fixture.destroy();
  });

  it('keeps shared checkbox themes instantaneous without changing selection, focus or disabled state', async () => {
    const fixture = TestBed.createComponent(ParticipationPortfolioComponent);
    fixture.componentRef.setInput('session', { revision: 1, permissions });
    fixture.detectChanges(); respond(); fixture.detectChanges();
    await Promise.resolve(); fixture.detectChanges();
    // Foco real y estilos computados necesitan que el componente este en el documento.
    document.body.appendChild(fixture.nativeElement);
    const inputs = Array.from(fixture.nativeElement.querySelectorAll('p-checkbox input')) as HTMLInputElement[];
    const controls = fixture.debugElement.queryAll(By.css('p-checkbox')).map(element => element.injector.get(NgModel).control);
    const component = fixture.componentInstance;
    const theme = document.createElement('link');
    theme.rel = 'stylesheet'; document.head.appendChild(theme);
    try {
      inputs[0].click(); fixture.detectChanges();
      await Promise.resolve(); fixture.detectChanges();
      expect(component.selectedIds).toEqual([8111]);
      for (const disabled of [false, true]) {
        controls.forEach(control => disabled ? control.disable() : control.enable());
        fixture.detectChanges();
        await Promise.resolve(); fixture.detectChanges();
        for (const scheme of ['light', 'dark', 'light']) {
          const href = `/assets/layout/styles/theme/theme-${scheme}/green/theme.css`;
          if (theme.getAttribute('href') !== href) {
            await new Promise<void>((resolve, reject) => {
              theme.onload = () => resolve(); theme.onerror = () => reject(new Error('Theme failed to load'));
              theme.href = href;
            });
          }
          if (!disabled) inputs[0].focus();
          fixture.detectChanges();
          const boxes = Array.from(fixture.nativeElement.querySelectorAll('.p-checkbox-box')) as HTMLElement[];
          const colors = boxes.map(() => new Set<string>());
          for (let frame = 0; frame < 12; frame++) {
            await new Promise<void>(resolve => requestAnimationFrame(() => resolve()));
            boxes.forEach((box, index) => {
              const style = getComputedStyle(box);
              expect(style.transitionProperty).toBe('none');
              colors[index].add(`${style.backgroundColor}/${style.borderTopColor}/${style.boxShadow}`);
            });
          }
          colors.forEach(values => expect(values.size).toBe(1));
          const icon = fixture.nativeElement.querySelector('.p-checkbox-icon') as HTMLElement;
          expect(getComputedStyle(icon).transitionProperty).toBe('none');
          expect(inputs.map(input => input.checked)).toEqual([true, false]);
          expect(inputs.every(input => input.disabled === disabled)).toBeTrue();
          expect(component.selectedIds).toEqual([8111]);
          if (!disabled) {
            expect(document.activeElement).toBe(inputs[0]);
            expect(getComputedStyle(boxes[0]).boxShadow).not.toBe('none');
          }
        }
      }
      controls.forEach(control => control.enable()); fixture.detectChanges();
      await Promise.resolve(); fixture.detectChanges();
      inputs[1].click(); fixture.detectChanges();
      expect([...component.selectedIds].sort()).toEqual([8104, 8111]);
      inputs[0].click(); fixture.detectChanges();
      expect(component.selectedIds).toEqual([8104]);
    } finally {
      theme.remove(); fixture.destroy(); fixture.nativeElement.remove();
    }
  });
});
