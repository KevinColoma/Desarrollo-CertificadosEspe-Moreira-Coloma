/**
 * Archivo: registration_browser.test.mjs. Modulo certificados.
 * Pruebas focalizadas con Angular y Brave reales y un servidor HTTP doble.
 * Solo memoria sintetica: ningun proceso Java, conexion Oracle o permiso E real.
 */
import assert from 'node:assert/strict';
import { mkdtemp, writeFile } from 'node:fs/promises';
import { sessionFixture } from './session_http_fixture.mjs';
import { runRegistrationBrowser } from '../registration_browser.mjs';
import { RegistrationGate } from '../registration_gate.mjs';

const base = 'http://127.0.0.1:14207';
const expires = () => new Date(Date.now() + 120000).toISOString();
const identity = { alias: 'lab-docente-a', permissions: ['VIEW_OWN_CONTEXT', 'VIEW_OWN_PARTICIPATIONS',
  'VIEW_OWN_INTERNAL_REQUESTS', 'CREATE_OWN_INTERNAL_REQUEST'] };
const preconditions = { identity, participation: { participationId: 8, observation: 'LAB4C-NEW' },
  priorCount: 0, authenticated: true, ownershipRevalidated: true };
const request = { method: 'POST', url: `${base}/api/v1.0/private/me/certificate-requests`,
  headers: { 'X-XSRF-TOKEN': 'in-memory-test-only' }, postData: '{"participationId":8}' };
let checks = 0;
for (const change of [
  { authenticated: false }, { ownershipRevalidated: false },
  { identity: { ...identity, alias: 'other' } },
  { identity: { ...identity, permissions: ['VIEW_OWN_CONTEXT'] } }, { priorCount: 1 },
  { participation: { participationId: 9, observation: 'LAB4C-NEW' } },
]) {
  const gate = new RegistrationGate(base, expires());
  assert.throws(() => gate.arm({ ...preconditions, ...change })); checks++;
}
for (const change of [
  { headers: {} }, { url: request.url + '?unexpected=1' }, { method: 'PUT' },
  { postData: '{"participationId":9}' }, { postData: '{"participationId":8,"personId":11}' },
  { url: request.url.replace('127.0.0.1', 'localhost') },
]) {
  const gate = new RegistrationGate(base, expires()); gate.arm(preconditions);
  assert.throws(() => gate.reserve({ ...request, ...change }));
  assert.throws(() => gate.reserve(request)); checks++;
}
const once = new RegistrationGate(base, expires()); once.arm(preconditions); once.reserve(request);
assert.equal(once.attempts, 1); assert.throws(() => once.reserve(request)); assert.throws(() => once.arm(preconditions)); checks++;
const expired = new RegistrationGate(base, '2000-01-01T00:00:00Z');
assert.throws(() => expired.arm(preconditions)); checks++;

const out = await mkdtemp('/tmp/opencode/sigi4c-session-browser-');
const fixture = await sessionFixture();
const cases = [];
async function scenario(name, config = {}) {
  fixture.reset();
  Object.assign(fixture.state, config.fixture || {});
  const directory = `${out}/${name}`;
  const { mkdir } = await import('node:fs/promises');
  await mkdir(directory, { mode: 0o700 });
  const result = await runRegistrationBrowser({
    out: directory, authorization: { phase: 'SIMULATED_ONLY', personId: 11, participationId: 8,
      businessCommitAuthorized: true, activeUntil: expires() },
    ownershipRevalidated: config.ownershipRevalidated ?? true, probeTimeout: 5000,
    onStage: config.onStage,
  });
  await writeFile(`${directory}/fixture-events.json`, JSON.stringify(fixture.state.events, null, 2), { mode: 0o600 });
  assert.equal(result.browserClosed, true, name);
  if (!config.failure) {
    assert.equal(result.success, true, JSON.stringify({ name, result }));
    assert.equal(result.postAttempts, 1); assert.equal(fixture.state.posts, 1);
    assert.equal(fixture.state.logouts, 1);
    assert.equal(result.httpResponse.status, 201);
    assert(result.responses.some(x => x.path.endsWith('/private/me') && x.status === 401));
    assert(result.responses.filter(x => x.path.endsWith('/private/me') && x.status === 200).length >= 5);
    for (const event of fixture.state.events.filter(x => x.authenticated)) assert(event.cookiePresent);
    for (const event of fixture.state.events.filter(x => x.method !== 'GET')) assert(event.csrfPresent);
    assert(result.responses.some(x => x.source === 'supervisor-fetch' && x.path.endsWith('/private/me')));
    assert(result.responses.some(x => x.source === 'angular-xhr' && x.path.endsWith('/private/me')));
  } else {
    assert.equal(result.success, false, name);
    assert.equal(fixture.state.posts, config.posts ?? 0, name);
    assert.equal(fixture.state.logouts, 0, name);
    if (config.error) assert.equal(result.error, config.error, name);
    if (config.source) assert(result.responses.some(x => x.status === 401 && x.source === config.source), name);
  }
  cases.push({ name, success: result.success, expectedFailure: !!config.failure,
    stage: result.stage, error: result.error, postAttempts: result.postAttempts, httpPosts: fixture.state.posts });
  console.log('PASS', name);
}
try {
  await scenario('stable-session');
  await scenario('slow-guard-context', { fixture: { contextDelay: 250 } });
  await scenario('login-rejected', { fixture: { rejectLogin: true }, failure: true });
  await scenario('read-only-permission', { fixture: { mode: 'readonly' }, failure: true });
  await scenario('foreign-participation', { fixture: { owned: false }, failure: true });
  await scenario('ownership-not-revalidated', { ownershipRevalidated: false, failure: true });
  await scenario('expired-guard', { fixture: { expireAtContext: 2 }, failure: true,
    error: 'AUTHENTICATED_REQUEST_401', source: 'angular-xhr' });
  await scenario('expired-supervisor-context', { fixture: { expireAtContext: 3 }, failure: true,
    error: 'AUTHENTICATED_REQUEST_401', source: 'supervisor-fetch' });
  await scenario('expired-before-arm', { failure: true, error: 'AUTHENTICATED_REQUEST_401',
    source: 'supervisor-fetch', onStage: async name => { if (name === 'BEFORE_ARM') fixture.state.expire = true; } });
  await scenario('csrf-denied-is-not-401', { failure: true, posts: 1,
    onStage: async name => { if (name === 'CONFIRM') fixture.state.rejectCsrf = true; } });
  await scenario('replay-blocked', { failure: true, posts: 1, error: 'POST_BLOCKED_NO_RETRY',
    onStage: async (name, { evaluate }) => {
      if (name === 'LOGOUT') await evaluate(`(async () => {
        const csrf = await (await fetch('/api/v1.0/dev/mock/csrf')).json();
        try { await fetch('/api/v1.0/private/me/certificate-requests', {method:'POST',
          headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token},
          body:'{"participationId":8}'}); } catch {}
      })()`);
    } });
  const summary = { oracleContacted: false, realBusinessPosts: 0, gateChecks: checks, cases };
  await writeFile(`${out}/summary.json`, JSON.stringify(summary, null, 2), { mode: 0o600 });
  console.log(`PASS: ${checks} comprobaciones de compuerta y ${cases.length} recorridos Angular/Brave. Evidencia: ${out}`);
} finally { await fixture.close(); }
