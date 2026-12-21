/**
 * Archivo: registration_gate.mjs. Modulo certificados.
 * Compuerta cerrada por defecto para el unico POST del escenario autorizado 11/8.
 * Una reserva o revocacion es irreversible, incluso ante respuesta perdida.
 */
import assert from 'node:assert/strict';
export class RegistrationGate {
  attempts = 0;
  armed = false;
  revoked = false;
  constructor(base, expiresAt) {
    this.base = new URL(base).origin;
    this.expiresAt = Date.parse(expiresAt);
  }
  arm({ identity, participation, priorCount, authenticated, ownershipRevalidated }) {
    assert(!this.revoked && this.attempts === 0 && Date.now() < this.expiresAt, 'GATE_CLOSED');
    assert(authenticated && ownershipRevalidated, 'AUTHENTICATION_OR_OWNERSHIP');
    assert.equal(identity.alias, 'lab-docente-a');
    for (const permission of ['VIEW_OWN_CONTEXT', 'VIEW_OWN_PARTICIPATIONS',
      'VIEW_OWN_INTERNAL_REQUESTS', 'CREATE_OWN_INTERNAL_REQUEST']) {
      assert(identity.permissions.includes(permission), 'REGISTRATION_PERMISSION');
    }
    assert.equal(participation.participationId, 8);
    assert.equal(participation.observation, 'LAB4C-NEW');
    assert.equal(priorCount, 0);
    this.armed = true;
  }
  revoke() { this.armed = false; this.revoked = true; }
  reserve(request) {
    assert(this.armed && !this.revoked && this.attempts === 0 && Date.now() < this.expiresAt, 'GATE_CLOSED');
    // Consumir ANTES de validar el cuerpo: un intento incorrecto tampoco admite reenvio.
    this.attempts = 1;
    this.revoke();
    const url = new URL(request.url);
    assert.equal(url.origin, this.base);
    assert.equal(url.pathname, '/api/v1.0/private/me/certificate-requests');
    assert.equal(url.search, '');
    assert.equal(request.method, 'POST');
    assert(/^\s*\{\s*"participationId"\s*:\s*8\s*\}\s*$/.test(request.postData || ''), 'EXACT_BODY');
    assert(Object.keys(request.headers || {}).some(key => key.toLowerCase() === 'x-xsrf-token'), 'CSRF_REQUIRED');
  }
}
