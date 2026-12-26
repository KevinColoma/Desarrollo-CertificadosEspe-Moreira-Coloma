/**
 * Archivo: app.menu.component.spec.ts. Modulo: certificados.
 * Verifica el menu lateral segun los permisos efectivos de la sesion local.
 */
import { of, firstValueFrom } from 'rxjs';
import { AuthService } from '../core/service/auth.service';
import { ADMIN_PANEL, ASSIGN_EXTERNAL_CASE, REGISTER_EXTERNAL_CASE, VIEW_ASSIGNED_EXTERNAL_CASES,
  VIEW_EXTERNAL_CASES, VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE } from '../core/auth/auth.types';
import { AppMenuComponent } from './app.menu.component';

describe('Menú de certificados por capacidades', () => {
  async function labels(permissions: string[], local = true): Promise<string[]> {
    const auth = jasmine.createSpyObj('AuthService', ['isLocalMode'], { permissions$: of(permissions) });
    auth.isLocalMode.and.returnValue(local);
    return (await firstValueFrom(new AppMenuComponent(auth as AuthService).appMenuItems$))
      .flatMap(group => group.items?.map(item => item.label) ?? []);
  }

  it('separa director y analista sin mantener el menú de recepción independiente', async () => {
    expect(await labels([REGISTER_EXTERNAL_CASE])).toEqual([]);
    expect(await labels([VIEW_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE])).toEqual(['Casos externos']);
    expect(await labels([VIEW_ASSIGNED_EXTERNAL_CASES])).toEqual(['Mis casos asignados']);
    expect(await labels([])).toEqual([]);
  });

  it('no muestra bandejas administrativas en WSO2', async () => {
    expect(await labels([VIEW_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE, REGISTER_EXTERNAL_CASE], false)).toEqual([]);
  });

  it('agrupa registro y bandeja del director en el mismo menú usando las rutas existentes', async () => {
    const auth = jasmine.createSpyObj('AuthService', ['isLocalMode'], {
      permissions$: of([VIEW_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE, REGISTER_EXTERNAL_CASE]),
    });
    auth.isLocalMode.and.returnValue(true);
    const groups = await firstValueFrom(new AppMenuComponent(auth as AuthService).appMenuItems$);
    expect(groups.length).toBe(1);
    expect(groups[0].items?.map(item => item.label)).toEqual(['Registrar caso externo', 'Casos externos']);
    expect(groups[0].items?.map(item => item.routerLink)).toEqual(['/certificados/recepcion', '/certificados/casos']);
  });

  it('muestra el panel de administración solo con el permiso correspondiente', async () => {
    expect(await labels([ADMIN_PANEL])).toEqual(['Panel de administración']);
    expect(await labels([VIEW_EXTERNAL_CASES, ASSIGN_EXTERNAL_CASE, REGISTER_EXTERNAL_CASE]))
      .toEqual(['Registrar caso externo', 'Casos externos']);
  });

  it('en la entrega 2 el analista registra y el director accede solo a panel y firmas', async () => {
    expect(await labels([REGISTER_EXTERNAL_CASE, VIEW_ASSIGNED_EXTERNAL_CASES]))
      .toEqual(['Registrar caso externo', 'Mis casos asignados']);
    expect(await labels([VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE]))
      .toEqual(['Resumen de investigación', 'Pendientes de firma']);
    expect(await labels([VIEW_DIRECTOR_DASHBOARD, CONFIRM_EXTERNAL_SIGNATURE], false)).toEqual([]);
  });
});
