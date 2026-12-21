/**
 * Archivo: read_only_browser.mjs. Modulo certificados.
 * Recorre Angular Oracle en modo lectura; bloquea el POST de solicitudes.
 * No registra cookies, tokens CSRF o cuerpos personales completos.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const out = resolve(process.argv[2]);
const expected = JSON.parse(await readFile(`${out}/D-http.json`, 'utf8'));
const base = 'http://127.0.0.1:14207';
let browser, socket, exited;
const responses = [];
let writeAttempt = false, serverFailure = false;
async function until(predicate, seconds = 20) {
  const deadline = Date.now() + seconds * 1000;
  while (Date.now() < deadline) {
    if (writeAttempt || serverFailure) throw new Error('READONLY_VIOLATION');
    if (await predicate()) return;
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  throw new Error('UI_STATE_TIMEOUT');
}
try {
  await mkdir(`${out}/browser-profile`, { mode: 0o700 });
  browser = spawn('/usr/bin/brave-browser', [
    '--headless', '--incognito', '--no-first-run', '--no-default-browser-check',
    '--disable-background-networking', '--disable-component-update',
    '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
    `--user-data-dir=${out}/browser-profile`, 'about:blank',
  ], { stdio: 'ignore', detached: true });
  exited = new Promise(resolve => browser.once('close', resolve));
  let port;
  await until(async () => {
    try {
      port = (await readFile(`${out}/browser-profile/DevToolsActivePort`, 'utf8')).split('\n')[0];
      return !!port;
    } catch (error) {
      if (error.code === 'ENOENT') return false;
      throw error;
    }
  });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  let sequence = 0;
  const pending = new Map();
  const call = (method, params = {}) => new Promise(resolve => {
    pending.set(++sequence, resolve);
    socket.send(JSON.stringify({ id: sequence, method, params }));
  });
  socket.onmessage = ({ data }) => {
    const item = JSON.parse(data);
    if (item.method === 'Network.responseReceived' && item.params.response.url.includes('/api/v1.0/')) {
      const response = item.params.response;
      responses.push({ path: new URL(response.url).pathname, status: response.status });
      if (response.status >= 500) serverFailure = true;
    }
    if (item.method === 'Fetch.requestPaused') {
      const { requestId, request } = item.params;
      const path = new URL(request.url).pathname;
      if (request.method === 'POST' && path === '/api/v1.0/private/me/certificate-requests') {
        writeAttempt = true;
        void call('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' });
      } else {
        void call('Fetch.continueRequest', { requestId });
      }
    }
    pending.get(item.id)?.(item);
    pending.delete(item.id);
  };
  const evaluate = async expression => {
    const response = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    if (response.error || response.result.exceptionDetails) throw new Error('UI_EVALUATION');
    return response.result.result.value;
  };
  const click = expression => until(() => evaluate(`(() => {
    const target = ${expression}; if (!target) return false; target.click(); return true;
  })()`));
  const button = name => click(`[...document.querySelectorAll('button')].find(x =>
    !x.disabled && x.textContent.trim() === ${JSON.stringify(name)})`);
  await call('Network.enable');
  await call('Network.setBlockedURLs', { urls: ['*://*.espe.edu.ec/*'] });
  await call('Fetch.enable', { patterns: [{ urlPattern: '*://127.0.0.1:14207/api/v1.0/private/me/certificate-requests*',
                                          requestStage: 'Request' }] });
  await call('Page.navigate', { url: `${base}/#/login` });
  await click("document.querySelector('p-dropdown .p-dropdown-trigger')");
  await click(`[...document.querySelectorAll('[role="option"]')].find(x => x.textContent.includes('Docente A — LAB4C'))`);
  await button('Ingresar');
  await until(() => evaluate(`document.body.textContent.includes('Participaciones encontradas: ${expected.participationCount}')`));
  const identity = await evaluate(`(async () => {
    const response = await fetch('/api/v1.0/private/me');
    const me = await response.json();
    return { status: response.status, alias: me.username, permissions: me.permissions };
  })()`);
  assert.equal(identity.status, 200);
  assert.equal(identity.alias, 'lab-docente-a');
  assert(!identity.permissions.includes('CREATE_OWN_INTERNAL_REQUEST'));
  await click("document.querySelector('button[aria-label^=\"Ver detalle de \"]')");
  await until(() => evaluate("!!document.querySelector('article.participation-detail h2')"));
  assert.equal(await evaluate(`[...document.querySelectorAll('button')].some(x =>
    !x.disabled && x.textContent.trim() === 'Solicitar certificado')`), false);
  await button('Volver al listado');
  await button('Ver solicitudes');
  await until(() => evaluate(`document.querySelector('#internal-request-list')?.textContent.includes(
    ${JSON.stringify(expected.certificateIdentifier)})`));
  await call('Page.reload');
  await until(() => evaluate(`document.body.textContent.includes('Participaciones encontradas: ${expected.participationCount}')`));
  await button('Ver solicitudes');
  await until(() => evaluate(`document.querySelector('#internal-request-list')?.textContent.includes(
    ${JSON.stringify(expected.certificateIdentifier)})`));
  assert(responses.some(x => /\/participations\/\d+$/.test(x.path) && x.status === 200));
  assert(responses.some(x => x.path.endsWith('/certificate-requests') && x.status === 200));
  assert.equal(writeAttempt, false);
  const image = await call('Page.captureScreenshot', { format: 'png' });
  await writeFile(`${out}/angular-oracle-readonly.png`, Buffer.from(image.result.data, 'base64'), { mode: 0o600 });
  const logout = await evaluate(`(async () => {
    const csrf = await (await fetch('/api/v1.0/dev/mock/csrf')).json();
    return (await fetch('/api/v1.0/dev/mock/session', { method: 'DELETE',
      headers: { [csrf.headerName]: csrf.token } })).status;
  })()`);
  assert.equal(logout, 204);
  await writeFile(`${out}/browser-result.json`, JSON.stringify({
    success: true, identity, responses, detailViewed: true, trackingViewed: true, reload: true,
    businessPostAttempts: 0, logout: true, oracleOriginCorrelatedByHost: true,
  }, null, 2), { mode: 0o600 });
  console.log('ANGULAR_ORACLE_READONLY_PASS');
} catch {
  console.error('ANGULAR_ORACLE_READONLY_FAILED');
  process.exitCode = 1;
} finally {
  socket?.close();
  if (browser) {
    try { process.kill(-browser.pid, 'SIGTERM'); } catch {}
    await exited;
  }
}
