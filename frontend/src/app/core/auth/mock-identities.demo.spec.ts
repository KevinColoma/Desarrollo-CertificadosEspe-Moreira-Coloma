/**
 * Archivo: mock-identities.demo.spec.ts. Modulo: certificados.
 * Comprueba el catalogo visual exclusivo de la demostracion, sin IDs ni permisos cliente.
 */
import { MOCK_IDENTITIES } from './mock-identities.demo';

describe('4C synthetic demo selector', () => {
  it('keeps the director and analysts without the retired reception login', () => {
    expect(MOCK_IDENTITIES.map(identity => identity.alias)).toEqual([
      'docente-carlos', 'docente-lucia', 'analista-paula', 'analista-marco', 'director-fernando',
      'director-demo', 'analista-uno', 'analista-dos',
    ]);
    expect(new Set(MOCK_IDENTITIES.map(identity => identity.alias)).size).toBe(8);
    expect(MOCK_IDENTITIES.some(identity => identity.alias === 'recepcion-demo')).toBeFalse();
    expect(MOCK_IDENTITIES.some(identity => identity.alias.includes('exdocente'))).toBeFalse();
  });

  it('labels every identity as synthetic without assigning person IDs or permissions', () => {
    MOCK_IDENTITIES.forEach(identity => {
      expect(identity.label).toContain('H2 sintético');
      expect(Object.keys(identity).sort()).toEqual(['alias', 'label']);
    });
  });
});
