/**
 * Archivo: administration.service.spec.ts. Modulo: certificados.
 * Verifica que cada operacion del panel use el endpoint, metodo y parametros esperados.
 */
import { of } from 'rxjs';
import { LocalSessionClient } from 'src/app/core/auth/local-session.client';
import { AdministrationService } from './administration.service';

describe('AdministrationService', () => {
  let session: jasmine.SpyObj<LocalSessionClient>;
  let service: AdministrationService;

  beforeEach(() => {
    session = jasmine.createSpyObj<LocalSessionClient>('LocalSessionClient', ['get', 'send', 'download']);
    session.get.and.returnValue(of([] as never));
    session.send.and.returnValue(of({} as never));
    session.download.and.returnValue(of(new Blob() as never));
    service = new AdministrationService(session);
  });

  it('consulta todos los recursos administrativos por GET', () => {
    service.overview();
    service.users();
    service.availablePersons('ana');
    service.roles();
    service.permissions();
    service.parameters();
    service.signers();
    service.signerPersons('patricia');
    service.templates();
    service.template(3);
    service.catalogs();
    service.notifications();
    service.backups();

    const gets = session.get.calls.allArgs().map(args => args[0]);
    expect(gets).toEqual([
      '/private/admin/overview', '/private/admin/users', '/private/admin/users/available-persons',
      '/private/admin/roles', '/private/admin/permissions', '/private/admin/parameters',
      '/private/admin/signers', '/private/admin/signers/persons', '/private/admin/templates',
      '/private/admin/templates/3', '/private/admin/catalogs', '/private/admin/notifications',
      '/private/admin/backups',
    ]);
    expect(session.get).toHaveBeenCalledWith('/private/admin/users/available-persons', { q: 'ana' });
    expect(session.get).toHaveBeenCalledWith('/private/admin/signers/persons', { q: 'patricia' });
  });

  it('envia mutaciones con su metodo HTTP y cuerpo', () => {
    service.createUser({ personId: 1, username: 'u', password: 'p', mustChangePassword: true, roleIds: [1] });
    service.updateUserRoles(2, [1, 2]);
    service.updateUserStatus(2, 'ACTIVO');
    service.resetPassword(2);
    service.resetPassword(2, 'Nueva123*');
    service.createRole('SOPORTE', 'Soporte');
    service.deleteRole(7);
    service.updateRolePermissions(7, [1, 2]);
    service.updateParameter('CERTIFICADO PREFIJO', 'CERT');
    service.createSigner({ personId: 1, newPerson: null, position: 'Dir', startDate: '2026-01-01',
      contentType: 'image/png', imageBase64: 'x', electronicSignature: null });
    service.updateSigner(3, { personId: 1, newPerson: null, position: 'Dir', startDate: '2026-01-01',
      contentType: null, imageBase64: null, electronicSignature: null, removeElectronicSignature: false });
    service.deactivateSigner(3);
    service.updateTemplate(3, 'v7', '<p>{{content}}</p>');
    service.upsertCatalogItem('AREA', { code: 'A', value: 'Área' });
    service.updateCatalogItem('AREA', 4, { value: 'Área 2' });
    service.importCatalogCsv('AREA', 'CODIGO,VALOR,ORDEN');
    service.generateBackup();
    service.downloadBackup(9);

    expect(session.send.calls.allArgs()).toEqual([
      ['POST', '/private/admin/users', { personId: 1, username: 'u', password: 'p', mustChangePassword: true, roleIds: [1] }],
      ['PUT', '/private/admin/users/2/roles', { roleIds: [1, 2] }],
      ['PUT', '/private/admin/users/2/status', { status: 'ACTIVO' }],
      ['POST', '/private/admin/users/2/reset-password', {}],
      ['POST', '/private/admin/users/2/reset-password', { newPassword: 'Nueva123*' }],
      ['POST', '/private/admin/roles', { name: 'SOPORTE', description: 'Soporte' }],
      ['DELETE', '/private/admin/roles/7', {}],
      ['PUT', '/private/admin/roles/7/permissions', { permissionIds: [1, 2] }],
      ['PUT', '/private/admin/parameters/CERTIFICADO%20PREFIJO', { value: 'CERT' }],
      ['POST', '/private/admin/signers', { personId: 1, newPerson: null, position: 'Dir', startDate: '2026-01-01', contentType: 'image/png', imageBase64: 'x', electronicSignature: null }],
      ['PUT', '/private/admin/signers/3', { personId: 1, newPerson: null, position: 'Dir', startDate: '2026-01-01', contentType: null, imageBase64: null, electronicSignature: null, removeElectronicSignature: false }],
      ['POST', '/private/admin/signers/3/deactivate', {}],
      ['PUT', '/private/admin/templates/3', { version: 'v7', content: '<p>{{content}}</p>' }],
      ['POST', '/private/admin/catalogs/AREA/items', { code: 'A', value: 'Área' }],
      ['PUT', '/private/admin/catalogs/AREA/items/4', { value: 'Área 2' }],
      ['POST', '/private/admin/catalogs/AREA/import', { csv: 'CODIGO,VALOR,ORDEN' }],
      ['POST', '/private/admin/backups', {}],
    ]);
    expect(session.download).toHaveBeenCalledWith('/private/admin/backups/9/download');
  });

  it('construye filtros opcionales de auditoria sin espacios vacios', () => {
    service.audit(0, 20);
    expect(session.get).toHaveBeenCalledWith('/private/admin/audit', { page: 0, size: 20 });

    session.get.calls.reset();
    service.audit(1, 50, ' LOGIN ', ' admin ', ' 2026-01-01 ', ' 2026-01-31 ');
    expect(session.get).toHaveBeenCalledWith('/private/admin/audit', {
      page: 1, size: 50, action: 'LOGIN', username: 'admin', from: '2026-01-01', to: '2026-01-31',
    });
  });
});
