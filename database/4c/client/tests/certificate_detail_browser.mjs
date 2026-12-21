/**
 * Archivo: certificate_detail_browser.mjs. Modulo certificados.
 * Recorrido visible de consulta y certificado ya emitido con Angular real y API doble.
 * Datos de la fixture existente, sin Oracle, PDF ni POST de solicitudes.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { sessionFixture } from './session_http_fixture.mjs';

const out = await mkdtemp('/tmp/opencode/sigi-certificate-detail-');
const fixture = await sessionFixture();
fixture.state.mode = 'readonly';
// Metadatos de backend/src/test/resources/requests/sigi4c-http-fixture.sql.
const issued = { requestId: 9101, participationId: 8101, status: 'EMITIDA',
  requestedAt: '2026-01-02T10:00:00.123456-05:00',
  certificate: { certificateId: 9501, identifier: 'SYNTHETIC-6A-CERT', issuedAt: '2026-01-03T12:00:00-05:00' } };
const registered = { requestId: 9102, participationId: 8102, status: 'REGISTRADA',
  requestedAt: '2026-01-02T10:00:00.123456-05:00', certificate: null };
fixture.state.requests = [registered, issued];
let browser, socket, exited, evaluate, businessAttempts = 0;
const responses = [];
const result = { success: false, stage: 'LOGIN', oracleContacted: false, businessPosts: 0, pdfGenerated: false };
async function until(predicate) {
  const deadline = Date.now() + 20000;
  while (Date.now() < deadline) {
    assert.equal(businessAttempts, 0);
    if (await predicate()) return;
    await new Promise(resolve => setTimeout(resolve, 50));
  }
  throw new Error('UI_TIMEOUT');
}
try {
  browser = spawn('/usr/bin/brave-browser', ['--headless', '--window-size=1280,900', '--incognito', '--no-first-run',
    '--no-default-browser-check', '--disable-background-networking', '--disable-component-update',
    '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
    '--user-data-dir=' + out + '/profile', 'about:blank'], { detached: true, stdio: 'ignore' });
  exited = new Promise(resolve => browser.once('close', resolve));
  let port;
  await until(async () => {
    try { port = (await readFile(out + '/profile/DevToolsActivePort', 'utf8')).split('\n')[0]; return !!port; }
    catch (error) { if (error.code === 'ENOENT') return false; throw error; }
  });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  let sequence = 0;
  const pending = new Map();
  const call = (method, params = {}) => new Promise(resolve => {
    pending.set(++sequence, resolve); socket.send(JSON.stringify({ id: sequence, method, params }));
  });
  socket.onmessage = ({ data }) => {
    const item = JSON.parse(data);
    if (item.method === 'Network.responseReceived' && item.params.response.url.includes('/api/v1.0/')) {
      responses.push({ path: new URL(item.params.response.url).pathname, status: item.params.response.status });
    }
    if (item.method === 'Fetch.requestPaused') {
      const { requestId, request } = item.params;
      if (request.method !== 'GET') {
        businessAttempts++;
        void call('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' });
      } else void call('Fetch.continueRequest', { requestId });
    }
    pending.get(item.id)?.(item); pending.delete(item.id);
  };
  evaluate = async expression => {
    const item = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    assert(!item.error && !item.result.exceptionDetails);
    return item.result.result.value;
  };
  const click = expression => until(() => evaluate(`(() => {
    const target = ${expression}; if (!target || target.disabled) return false; target.click(); return true;
  })()`));
  const button = text => click(`[...document.querySelectorAll('button')].find(el =>
    !el.disabled && el.textContent.trim() === ${JSON.stringify(text)})`);
  await call('Network.enable');
  await call('Network.setBlockedURLs', { urls: ['*://*.espe.edu.ec/*'] });
  await call('Fetch.enable', { patterns: [{
    urlPattern: '*://127.0.0.1:14207/api/v1.0/private/me/certificate-requests*', requestStage: 'Request',
  }] });
  await call('Page.navigate', { url: 'http://127.0.0.1:14207/#/login' });
  await click("document.querySelector('p-dropdown .p-dropdown-trigger')");
  await click(`[...document.querySelectorAll('[role="option"]')].find(el => el.textContent.includes('Docente A — LAB4C'))`);
  await button('Ingresar');
  await until(() => evaluate("!!document.querySelector('#internal-requests-title')"));
  await button('Ver solicitudes');
  await until(() => evaluate("document.querySelector('#internal-request-list')?.textContent.includes('SYNTHETIC-6A-CERT')"));
  result.stage = 'REGISTERED_DETAIL';
  await click("document.querySelector('button[aria-label=\"Ver detalle de solicitud 9102\"]')");
  await until(() => evaluate("document.querySelector('.internal-request-detail')?.textContent.includes('no tiene un certificado emitido')"));
  await button('Volver a solicitudes');
  await until(() => evaluate("!document.querySelector('.internal-request-detail')"));
  result.stage = 'ISSUED_DETAIL';
  await click("document.querySelector('button[aria-label=\"Ver detalle de solicitud 9101\"]')");
  await until(() => evaluate("document.querySelector('.internal-request-detail')?.textContent.includes('SYNTHETIC-6A-CERT')"));
  assert(await evaluate("document.querySelector('.internal-request-detail').textContent.includes('03/01/2026 12:00:00-05:00')"));
  assert(await evaluate("document.querySelector('.internal-request-detail').textContent.includes('descarga PDF todavía no está habilitada')"));
  assert.equal(await evaluate(`[...document.querySelectorAll('button')].some(el => /Descargar|Emitir|Solicitar certificado/.test(el.textContent))`), false);
  await evaluate(`(async () => {
    const animations = document.querySelector('.p-dialog').getAnimations({subtree: true})
      .filter(animation => animation.effect.getComputedTiming().iterations !== Infinity);
    await Promise.all(animations.map(animation => animation.finished.catch(() => {})));
  })()`);
  const image = await call('Page.captureScreenshot', { format: 'png' });
  await writeFile(out + '/issued-certificate-metadata.png', Buffer.from(image.result.data, 'base64'), { mode: 0o600 });
  result.stage = 'CLOSE_ISSUED_CLICK';
  await button('Volver a solicitudes');
  result.stage = 'CLOSE_ISSUED_WAIT';
  await until(() => evaluate("!document.querySelector('.internal-request-detail')"));
  assert(await evaluate("document.querySelector('#internal-request-list').textContent.includes('Solicitud N.º 9101')"));
  result.stage = 'RELOAD';
  await call('Page.reload');
  await until(() => evaluate("!!document.querySelector('#internal-requests-title')"));
  await button('Ver solicitudes');
  result.stage = 'ISSUED_VIEW';
  await button('Ver certificados emitidos');
  await until(() => evaluate("document.querySelector('#internal-requests-title')?.textContent.includes('Mis certificados emitidos')"));
  await until(() => evaluate("document.querySelector('#internal-request-list')?.textContent.includes('SYNTHETIC-6A-CERT')"));
  assert.equal(await evaluate("document.querySelector('#internal-request-list').textContent.includes('Solicitud N.º 9102')"), false);
  const catalog = await call('Page.captureScreenshot', { format: 'png' });
  await writeFile(out + '/issued-certificates-list.png', Buffer.from(catalog.result.data, 'base64'), { mode: 0o600 });
  await click("document.querySelector('button[aria-label=\"Ver detalle de solicitud 9101\"]')");
  await until(() => evaluate("document.querySelector('.internal-request-detail')?.textContent.includes('SYNTHETIC-6A-CERT')"));
  await button('Volver a solicitudes');
  await until(() => evaluate("!document.querySelector('.internal-request-detail')"));
  result.stage = 'LOGOUT';
  const logout = await evaluate(`(async () => {
    const csrf = await (await fetch('/api/v1.0/dev/mock/csrf')).json();
    return (await fetch('/api/v1.0/dev/mock/session', {method:'DELETE',headers:{[csrf.headerName]:csrf.token}})).status;
  })()`);
  assert.equal(logout, 204);
  assert.equal(fixture.state.posts, 0);
  assert.equal(businessAttempts, 0);
  assert(responses.some(item => item.path.endsWith('/certificate-requests/9101') && item.status === 200));
  assert(responses.some(item => item.path.endsWith('/certificate-requests/9102') && item.status === 200));
  result.success = true;
  result.reload = true;
  result.issuedView = true;
  result.logout = true;
  console.log('PASS fichas, recarga y vista de certificados emitidos sinteticos; cero POST de negocio. Evidencia:', out);
} catch (error) {
  result.error = error.message === 'UI_TIMEOUT' ? 'UI_TIMEOUT' : 'ASSERTION_OR_CDP_FAILURE';
  if (evaluate) {
    result.navigationDiagnostic = await evaluate(`(() => ({
      articleCount: document.querySelectorAll('.internal-request-detail').length,
      heading: document.querySelector('.internal-request-detail h3')?.textContent,
      dialogs: document.querySelectorAll('.p-dialog').length,
      backButtons: [...document.querySelectorAll('button')].filter(el => el.textContent.trim() === 'Volver a solicitudes')
        .map(el => ({visible: el.getClientRects().length > 0, disabled: el.disabled,
          insideDialog: !!el.closest('.p-dialog'), display: getComputedStyle(el).display}))
    }))()`);
  }
  process.exitCode = 1;
  console.error('FAILED', result.stage, result.error, 'Evidencia:', out);
} finally {
  socket?.close();
  if (browser) { try { process.kill(-browser.pid, 'SIGTERM'); } catch {} await exited; }
  result.responses = responses;
  result.businessAttempts = businessAttempts;
  result.fixtureEvents = fixture.state.events;
  await writeFile(out + '/result.json', JSON.stringify(result, null, 2), { mode: 0o600 });
  await fixture.close();
}
