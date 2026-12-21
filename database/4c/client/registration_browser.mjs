/**
 * Archivo: registration_browser.mjs. Modulo certificados.
 * Consumidor E: Angular real, sesion estable y un unico POST autorizado.
 * Traza permitida por lista blanca; nunca persiste cookies, CSRF o IDs de sesion.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdir, readFile, writeFile, access } from 'node:fs/promises';
import { resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { RegistrationGate } from './registration_gate.mjs';

const api = '/api/v1.0';
const requestPath = `${api}/private/me/certificate-requests`;
const hasHeader = (headers, name) => Object.keys(headers || {}).some(key => key.toLowerCase() === name);
const safeRoute = url => {
  const parsed = new URL(url);
  return ['#/login', '#/certificados'].includes(parsed.hash) ? parsed.hash.slice(1)
    : ['/login', '/certificados', '/'].includes(parsed.pathname) ? parsed.pathname : 'other';
};

// Costura local de pruebas: no arranca servidores ni obtiene permiso Oracle por si misma.
export async function runRegistrationBrowser({ out, authorization, ownershipRevalidated,
  base = 'http://127.0.0.1:14207', onStage = async () => {}, probeTimeout = 25000 }) {
  assert.equal(new URL(base).hostname, '127.0.0.1');
  assert.equal(authorization.personId, 11);
  assert.equal(authorization.participationId, 8);
  assert.equal(authorization.businessCommitAuthorized, true);
  const gate = new RegistrationGate(base, authorization.activeUntil);
  const result = { success: false, stage: 'START', postAttempts: 0, simulated: authorization.phase === 'SIMULATED_ONLY',
    events: [], responses: [], routes: [] };
  let browser, socket, exited, evaluate, fatal, loginCompleted = false, postNetworkId, postResponse, postFinished;
  let logoutExpected = false;
  const requests = new Map();
  const cookiePresence = new Map();
  const record = value => result.events.push({ order: result.events.length + 1, stage: result.stage, ...value });
  const stop = code => { fatal ||= code; gate.revoke(); };
  const active = () => {
    if (Date.now() >= Date.parse(authorization.activeUntil)) stop('AUTHORIZATION_EXPIRED');
    if (fatal) throw new Error(fatal);
  };
  async function stage(name) { result.stage = name; await onStage(name, { evaluate, result }); active(); }
  async function until(predicate, duration = probeTimeout) {
    const deadline = Date.now() + duration;
    while (Date.now() < deadline) {
      active();
      if (await predicate()) return;
      await new Promise(resolve => setTimeout(resolve, 50));
    }
    throw new Error('UI_STATE_TIMEOUT');
  }
  try {
    active();
    await mkdir(`${out}/browser-profile`, { mode: 0o700 });
    browser = spawn('/usr/bin/brave-browser', [
      '--headless', '--incognito', '--no-first-run', '--no-default-browser-check',
      '--disable-background-networking', '--disable-component-update',
      '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
      '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
      `--user-data-dir=${out}/browser-profile`, 'about:blank',
    ], { stdio: 'ignore', detached: true });
    exited = new Promise(resolve => { browser.once('close', resolve); browser.once('error', resolve); });
    let port;
    await until(async () => {
      try { port = (await readFile(`${out}/browser-profile/DevToolsActivePort`, 'utf8')).split('\n')[0]; return !!port; }
      catch (error) { if (error.code === 'ENOENT') return false; throw error; }
    });
    const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
    socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
    await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
    let sequence = 0;
    const pending = new Map();
    const call = (method, params = {}) => new Promise((resolve, reject) => {
      const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP_TIMEOUT')); }, 10000);
      const id = ++sequence;
      pending.set(id, item => { clearTimeout(timer); resolve(item); });
      socket.send(JSON.stringify({ id, method, params }));
    });
    socket.onmessage = ({ data }) => {
      const item = JSON.parse(data);
      if (item.method === 'Page.navigatedWithinDocument' || item.method === 'Page.frameNavigated') {
        const url = item.params.url || item.params.frame?.url;
        if (url?.startsWith(base)) result.routes.push({ order: result.events.length + 1, route: safeRoute(url) });
      }
      if (item.method === 'Network.requestWillBeSent' && item.params.request.url.startsWith(`${base}${api}/`)) {
        const { request, requestId, type, initiator } = item.params;
        const entry = { number: requests.size + 1, method: request.method, path: new URL(request.url).pathname,
          source: type === 'XHR' ? 'angular-xhr' : hasHeader(request.headers, 'x-sigi4c-probe')
            ? 'supervisor-fetch' : 'browser-fetch',
          initiatorType: initiator?.type || 'other', cookiePresent: cookiePresence.get(requestId) ?? null,
          csrfPresent: hasHeader(request.headers, 'x-xsrf-token') };
        requests.set(requestId, entry);
        record({ event: 'request', ...entry });
        if (request.method === 'POST' && entry.path === requestPath) postNetworkId = requestId;
        if (request.method === 'DELETE' && !logoutExpected) stop('UNEXPECTED_LOGOUT');
      }
      if (item.method === 'Network.requestWillBeSentExtraInfo') {
        cookiePresence.set(item.params.requestId, hasHeader(item.params.headers, 'cookie'));
        const entry = requests.get(item.params.requestId);
        if (entry) {
          entry.cookiePresent = hasHeader(item.params.headers, 'cookie');
          record({ event: 'request-metadata', number: entry.number, cookiePresent: entry.cookiePresent });
        }
      }
      if (item.method === 'Network.responseReceived') {
        const entry = requests.get(item.params.requestId);
        if (entry) {
          const response = item.params.response;
          const value = { method: entry.method, path: entry.path, status: response.status,
            source: entry.source, number: entry.number, setCookiePresent: hasHeader(response.headers, 'set-cookie') };
          result.responses.push(value);
          record({ event: 'response', ...value });
          if (entry.method === 'POST' && entry.path === `${api}/dev/mock/session` && response.status === 204) loginCompleted = true;
          if (loginCompleted && response.status === 401) stop('AUTHENTICATED_REQUEST_401');
          if (response.status >= 500) stop('SERVER_FAILURE');
          if (item.params.requestId === postNetworkId) {
            const location = response.headers.Location || response.headers.location || '';
            postResponse = { status: response.status,
              location: /^\/api\/v1\.0\/private\/me\/certificate-requests\/\d+$/.test(location) ? location : null };
          }
        }
      }
      if (item.method === 'Network.loadingFinished' && item.params.requestId === postNetworkId) postFinished = true;
      if (item.method === 'Fetch.requestPaused') {
        const { requestId, request } = item.params;
        (async () => {
          if (request.method === 'POST' && new URL(request.url).pathname === requestPath) {
            try {
              active(); gate.reserve(request);
              await writeFile(`${out}/E-post-dispatched.json`, JSON.stringify({ attempt: 1,
                personId: 11, participationId: 8, dispatchedUtc: new Date().toISOString() }),
              { mode: 0o600, flag: 'wx' });
              await call('Fetch.continueRequest', { requestId });
            } catch {
              stop('POST_BLOCKED_NO_RETRY');
              await call('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' });
            }
          } else await call('Fetch.continueRequest', { requestId });
        })().catch(() => stop('CDP_INTERCEPTION_FAILURE'));
      }
      pending.get(item.id)?.(item);
      pending.delete(item.id);
    };
    evaluate = async expression => {
      const response = await call('Runtime.evaluate', {
        expression: expression + '\n//# sourceURL=sigi4c-supervisor-probe.js',
        awaitPromise: true, returnByValue: true,
      });
      if (response.error || response.result.exceptionDetails) throw new Error('UI_EVALUATION');
      return response.result.result.value;
    };
    const click = expression => until(() => evaluate(`(() => {
      const target = ${expression}; if (!target) return false; target.click(); return true;
    })()`));
    const button = label => click(`[...document.querySelectorAll('button')].find(el =>
      !el.disabled && el.textContent.trim() === ${JSON.stringify(label)})`);
    const get = async path => {
      const value = await evaluate(`(async () => {
        const response = await fetch(${JSON.stringify(api + path)}, {credentials: 'same-origin',
          headers: {'X-Sigi4c-Probe': 'session-read'}});
        return {status: response.status, data: response.ok ? await response.json() : null};
      })()`);
      active();
      assert.equal(value.status, 200, 'HTTP_READ_FAILED');
      return value.data;
    };
    const identity = async () => {
      const me = await get('/private/me');
      assert.equal(me.username, 'lab-docente-a');
      assert(me.roles.includes('DOCENTE'), 'TEACHER_IDENTITY');
      return { alias: me.username, permissions: me.permissions };
    };
    await call('Network.enable');
    await call('Page.enable');
    await call('Network.setBlockedURLs', { urls: ['*://*.espe.edu.ec/*'] });
    await call('Fetch.enable', { patterns: [{ urlPattern: `${base}${requestPath}*`, requestStage: 'Request' }] });
    await stage('LOGIN');
    await call('Page.navigate', { url: `${base}/#/login` });
    await click("document.querySelector('p-dropdown .p-dropdown-trigger')");
    await click(`[...document.querySelectorAll('[role="option"]')].find(el => el.textContent.includes('Docente A — LAB4C'))`);
    await button('Ingresar');
    // El menu no demuestra que el guard/lazy loading ni la consulta hayan finalizado.
    await until(() => evaluate(`location.hash === '#/certificados'
      && !!document.querySelector('app-participation-portfolio tbody tr button[aria-label^="Ver detalle de "]')`));
    await stage('STABLE_CONTEXT');
    const first = await identity();
    const second = await identity();
    assert.deepEqual(second, first, 'IDENTITY_CHANGED');
    const target = await get('/private/me/participations/8');
    assert.equal(target.participationId, 8);
    assert.equal(target.observation, 'LAB4C-NEW');
    const prior = await get('/private/me/certificate-requests?participationId=8');
    assert.equal(prior.totalElements, 0);
    result.identity = first;
    await stage('DETAIL');
    assert.equal(await evaluate(`[...document.querySelectorAll('tbody tr')].filter(row =>
      row.textContent.includes(${JSON.stringify(target.name)}) && row.textContent.includes('Inicio no registrado')).length`), 1);
    await click(`[...document.querySelectorAll('tbody tr')].find(row =>
      row.textContent.includes(${JSON.stringify(target.name)}) && row.textContent.includes('Inicio no registrado'))
      ?.querySelector('button[aria-label^="Ver detalle de "]')`);
    await until(() => evaluate("document.querySelector('article.participation-detail')?.textContent.includes('LAB4C-NEW')"));
    await until(() => evaluate("document.querySelector('app-participation-request')?.textContent.includes('No hay una solicitud interna registrada')"));
    await stage('BEFORE_ARM');
    // Nueva lectura despues de navegar: un contexto anterior no arma una sesion ya caducada.
    const current = await identity();
    assert.deepEqual(current, first, 'IDENTITY_CHANGED');
    gate.arm({ identity: current, participation: target, priorCount: prior.totalElements,
      authenticated: loginCompleted, ownershipRevalidated });
    await button('Solicitar certificado');
    await stage('CONFIRM');
    await button('Confirmar solicitud'); // Un solo click funcional; nunca reintentar.
    await stage('WAIT_POST_RESPONSE');
    await until(() => postResponse && postFinished, 30000);
    result.httpResponse = postResponse;
    assert.equal(postResponse.status, 201);
    const body = await call('Network.getResponseBody', { requestId: postNetworkId });
    assert(!body.error);
    const response = JSON.parse(body.result.base64Encoded ? Buffer.from(body.result.body, 'base64').toString() : body.result.body);
    result.httpResponse.request = { requestId: response.requestId, participationId: response.participationId,
      status: response.status, requestedAt: response.requestedAt };
    assert(Number.isSafeInteger(response.requestId) && response.requestId > 0);
    assert.equal(response.participationId, 8); assert.equal(response.status, 'REGISTRADA');
    await until(() => evaluate(`document.querySelector('app-participation-request')?.textContent.includes('Solicitud N.º ${response.requestId}')`));
    await stage('LOGOUT');
    logoutExpected = true;
    const logout = await evaluate(`(async () => {
      const csrf = await (await fetch('${api}/dev/mock/csrf', {credentials: 'same-origin',
        headers: {'X-Sigi4c-Probe': 'session-read'}})).json();
      return (await fetch('${api}/dev/mock/session', {method: 'DELETE', credentials: 'same-origin',
        headers: {[csrf.headerName]: csrf.token, 'X-Sigi4c-Probe': 'expected-logout'}})).status;
    })()`);
    assert.equal(logout, 204);
    result.logout = true;
    result.success = true;
  } catch (error) {
    result.error = fatal || (['UI_STATE_TIMEOUT', 'UI_EVALUATION', 'CDP_TIMEOUT'].includes(error.message)
      ? error.message : 'PRECONDITION_OR_CONTRACT_FAILED');
    gate.revoke();
  } finally {
    result.postAttempts = gate.attempts;
    result.postResponseObserved = !!postResponse;
    result.requiresReadOnlyReconciliation = gate.attempts > 0 && !result.success;
    result.endedUtc = new Date().toISOString();
    socket?.close();
    if (browser) {
      try { process.kill(-browser.pid, 'SIGTERM'); } catch {}
      let timer;
      await Promise.race([exited, new Promise(resolve => { timer = setTimeout(resolve, 5000); })]);
      clearTimeout(timer);
      if (browser.exitCode === null && browser.signalCode === null) {
        try { process.kill(-browser.pid, 'SIGKILL'); } catch {}
        await exited;
      }
      result.browserClosed = browser.exitCode !== null || browser.signalCode !== null;
    }
    await writeFile(`${out}/E-browser-result.json`, JSON.stringify(result, null, 2), { mode: 0o600, flag: 'wx' });
  }
  return result;
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  // CLI operativa cerrada: no acepta aprobaciones simuladas ni ventanas ya cerradas.
  const out = resolve(process.argv[2]);
  const authorization = JSON.parse(await readFile(`${out}/E-authorization.json`, 'utf8'));
  let closed = false;
  try { await access(`${out}/E-authorization.closed.json`); closed = true; } catch (error) {
    if (error.code !== 'ENOENT') throw error;
  }
  assert(!closed && authorization.phase === 'E' && authorization.businessPostAttemptsMax === 1);
  assert(authorization.reference?.startsWith('USER_EXPLICIT_E_'));
  const before = JSON.parse(await readFile(`${out}/E-read-before.json`, 'utf8'));
  assert.deepEqual(before.candidate, [['11', '8', 'LAB4C-NEW', 'REGISTRADA', 'LAB4C-DOC-A']]);
  assert.deepEqual(before.regOwnership, [['11', '8']]);
  assert.deepEqual(before.regPrior, []);
  const result = await runRegistrationBrowser({ out, authorization, ownershipRevalidated: true });
  console.log(result.success ? 'E_SINGLE_POST_CONFIRMED' : 'E_STOPPED_NO_RETRY');
  if (!result.success) process.exitCode = 1;
}
