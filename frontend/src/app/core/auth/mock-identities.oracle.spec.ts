/**
 * Archivo: mock-identities.oracle.spec.ts. Modulo: certificados.
 * El selector Oracle no reutiliza nombres históricos, IDs H2 ni permisos del cliente.
 */
import { MOCK_IDENTITIES } from './mock-identities.oracle';

describe('4C Oracle laboratory selector', () => {
  it('uses only the three approved synthetic aliases', () => {
    expect(MOCK_IDENTITIES.map(identity => identity.alias)).toEqual([
      'lab-docente-a', 'lab-docente-b', 'lab-analista',
    ]);
    expect(new Set(MOCK_IDENTITIES.map(identity => identity.alias)).size).toBe(3);
  });

  it('labels the source without assigning IDs or permissions', () => {
    MOCK_IDENTITIES.forEach(identity => {
      expect(identity.label).toContain('LAB4C sintético (Oracle)');
      expect(identity.label).not.toContain('H2');
      expect(Object.keys(identity).sort()).toEqual(['alias', 'label']);
    });
  });
});
