/**
 * Archivo: participation-detail.component.spec.ts. Modulo: certificados.
 * Verifica las fichas por categoria, los datos opcionales y el ciclo del dialogo.
 */
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { CertificadosModule } from '../../certificados.module';
import { ParticipationDetailResponseDTO } from '../../interfaces/participation-api.interface';
import { ParticipationDetailComponent } from './participation-detail.component';

describe('ParticipationDetailComponent', () => {
  const url = '/api/v1.0/private/me/participations';
  const common = {
    participationId: 21, name: 'Registro de investigación', participationStatus: 'COMPLETADA' as const,
    startDate: '2025-07-02T23:58:01', endDate: null, observation: '<b>Texto registrado</b>',
    functions: [{ name: 'Autora', description: 'Función principal' }, { name: 'Editor, edición', description: null }],
    relatedProjects: [],
  };
  const activity = { activityId: 51, name: 'Actividad de investigación', description: '<em>Descripción</em>' };
  let fixture: ComponentFixture<ParticipationDetailComponent>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [CertificadosModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [provideRouter([])],
    });
    fixture = TestBed.createComponent(ParticipationDetailComponent);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectNone(req => req.url.startsWith(url));
  });

  afterEach(async () => {
    fixture.componentRef.setInput('participationId', null);
    fixture.detectChanges();
    await fixture.whenStable();
    http.verify();
  });

  function open(id = 21) {
    fixture.componentRef.setInput('participationId', id);
    fixture.detectChanges();
    return http.expectOne(`${url}/${id}`);
  }

  function content(): string {
    return fixture.nativeElement.textContent;
  }

  const categoryCases: { detail: ParticipationDetailResponseDTO; expected: string[] }[] = [
    {
      detail: {
        ...common, category: 'PROYECTO', activity: null, directProject: {
          projectId: 60, name: common.name, code: 'P-60', status: 'EN_EJECUCION',
          startDate: '2024-05-10T14:05:09', endDate: null, settlementDate: null, statusObservation: 'En revisión',
        },
      },
      expected: ['Proyecto de participación directa', 'P-60', 'EN_EJECUCION', '10/05/2024 14:05:09', 'En revisión'],
    },
    {
      detail: { ...common, category: 'LIBRO', directProject: null, activity: {
        ...activity, categoryDetails: {
          bookId: 61, isbn: null, publisher: 'Editorial', edition: 'Segunda', language: 'Español',
          publicationDate: '2024-02-03T00:00:00',
        },
      } },
      expected: ['ISBN', 'No registrado', 'Editorial', 'Segunda', 'Español', '03/02/2024 00:00:00'],
    },
    {
      detail: { ...common, category: 'PUBLICACION', directProject: null, activity: {
        ...activity, categoryDetails: {
          publicationId: 62, doi: '10.0000/ejemplo', journal: 'Revista', publicationDate: null,
          sjr: 0.1234, quartile: 'Q2', hIndex: 0, issn: '1234-5678',
        },
      } },
      expected: ['10.0000/ejemplo', 'Revista', '0.1234', 'Q2', '1234-5678'],
    },
    {
      detail: { ...common, category: 'GRUPO', directProject: null, activity: {
        ...activity, categoryDetails: { groupId: 63, code: 'G-63', institutionalStatus: 'RECONOCIDO' },
      } },
      expected: ['G-63', 'RECONOCIDO'],
    },
    {
      detail: { ...common, category: 'RED', directProject: null, activity: {
        ...activity, categoryDetails: { networkId: 64, scope: 'Regional', institutionalStatus: null },
      } },
      expected: ['Alcance', 'Regional', 'No registrado'],
    },
  ];

  for (const { detail, expected } of categoryCases) {
    it(`renders the ${detail.category} detail with its own fields and local date-time`, () => {
      open().flush(detail);
      fixture.detectChanges();
      for (const label of expected) {
        expect(content()).toContain(label);
      }
      expect(content()).toContain('02/07/2025 23:58:01');
      expect(content()).toContain('<b>Texto registrado</b>');
      expect(fixture.nativeElement.querySelector('.participation-detail b')).toBeNull();
      expect(content()).toContain('Editor, edición');
      expect(content()).toContain('Función principal');
      expect(content()).not.toContain('Vigente');
      if (detail.category === 'PROYECTO') {
        expect(content()).not.toContain('Proyectos vinculados');
      } else {
        expect(content()).toContain('Sin proyectos vinculados');
        expect(content()).toContain('<em>Descripción</em>');
      }
      if (detail.category === 'PUBLICACION') {
        const fields: HTMLElement[] = Array.from(fixture.nativeElement.querySelectorAll('.detail-fields > div'));
        const index = fields.find(field => field.querySelector('dt')?.textContent === 'Índice H');
        expect(index?.querySelector('dd')?.textContent).toBe('0');
      }
    });
  }

  it('distinguishes a missing subcategory record and renders all linked projects', () => {
    open().flush({
      ...common, category: 'GRUPO', directProject: null, activity: { ...activity, categoryDetails: null },
      relatedProjects: [
        { projectId: 71, name: 'Proyecto uno', code: 'P-71', status: 'CREADO', linkObservation: 'Vínculo registrado' },
        { projectId: 72, name: 'Proyecto dos', code: null, status: 'CERRADO', linkObservation: null },
      ],
    });
    fixture.detectChanges();
    expect(content()).toContain('No hay ficha específica registrada');
    expect(content()).toContain('Proyectos vinculados a la actividad');
    expect(content()).toContain('Proyecto uno');
    expect(content()).toContain('Proyecto dos');
    expect(content()).toContain('Vínculo registrado');
    expect(content()).not.toContain('participación directa');
  });

  it('shows a neutral 404 and can retry a 503 for the same selected record', () => {
    open().flush({ message: 'No revelar el propietario' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(content()).toContain('Participación no disponible');
    expect(content()).not.toContain('No revelar el propietario');
    expect(content()).not.toContain('Reintentar detalle');

    open(22).flush(null, { status: 503, statusText: 'Service Unavailable' });
    fixture.detectChanges();
    expect(content()).toContain('no está disponible en este momento');
    fixture.nativeElement.querySelector('button[label="Reintentar detalle"]').click();
    http.expectOne(`${url}/22`).flush({ ...categoryCases[0].detail, participationId: 22 });
    fixture.detectChanges();
    expect(content()).toContain('P-60');
  });

  it('cancels a pending detail when opening another record or closing the dialog', () => {
    const previous = open();
    const current = open(22);
    expect(previous.cancelled).toBeTrue();
    fixture.componentInstance.close();
    fixture.detectChanges();
    expect(current.cancelled).toBeTrue();
    http.expectNone(req => req.url.startsWith(url));
  });
});
