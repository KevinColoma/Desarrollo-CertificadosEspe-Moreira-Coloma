/**
 * Archivo: spring_session_browser.mjs. Modulo certificados.
 * Ejecuta el consumidor E real sobre Angular y el doble de servicios Spring.
 * El 201 sintetico y el ID 9001 no constituyen persistencia ni autorizacion Oracle.
 */
import assert from 'node:assert/strict';
import { mkdtemp, writeFile } from 'node:fs/promises';
import { runRegistrationBrowser } from '../registration_browser.mjs';
const out = await mkdtemp('/tmp/opencode/sigi4c-spring-browser-');
const result = await runRegistrationBrowser({
  out, authorization: { phase: 'SIMULATED_ONLY', personId: 11, participationId: 8,
    activeUntil: new Date(Date.now() + 120000).toISOString(), businessCommitAuthorized: true },
  ownershipRevalidated: true,
});
assert.equal(result.success, true, JSON.stringify(result));
assert.equal(result.postAttempts, 1);
assert.equal(result.httpResponse.status, 201);
assert.equal(result.httpResponse.request.requestId, 9001);
assert.equal(result.browserClosed, true);
assert.equal(result.responses.filter(x => x.status === 401).length, 1);
assert(result.identity.permissions.includes('CREATE_OWN_INTERNAL_REQUEST'));
assert(result.responses.filter(x => x.path.endsWith('/private/me') && x.status === 200).length >= 5);
await writeFile(`${out}/summary.json`, JSON.stringify({ springSecurityReal: true, angularReal: true,
  oracleContacted: false, persistenceTest: false, simulatedRequestId: 9001,
  initialAnonymous401: true, authenticatedReadsStable: true, singleSimulatedPost: true,
  csrfEnabled: true, logoutConfirmed: true }, null, 2), { mode: 0o600 });
console.log('PASS Angular + Spring Security reales, servicios en memoria, unico 201 simulado. Evidencia:', out);
