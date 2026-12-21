/**
 * Archivo: technical-pdf-browser-check.mjs. Modulo: certificados.
 * Un recorrido Angular -> Spring Boot -> PDF sintetico usando el host H2 existente.
 * Brave solo consume/descarga: no genera PDF. Cierra todos los procesos y no usa Oracle.
 */
import assert from 'node:assert/strict';
import { spawn, execFileSync } from 'node:child_process';
import { mkdtemp, mkdir, readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { dirname } from 'node:path';
import { createHash } from 'node:crypto';
import net from 'node:net';
import { homedir } from 'node:os';

process.umask(0o077);
const root = fileURLToPath(new URL('../../', import.meta.url));
const out = await mkdtemp('/tmp/opencode/sigi-technical-pdf-flow-');
await mkdir(out + '/downloads');
const origin = 'http://127.0.0.1:14206';
const children = [];
const requests = new Map(), pending = new Map();
const result = { success: false, stage: 'START', oracleContacted: false, businessAttempts: 0, pdfGets: 0,
  responses: [], pdfGeneratedBy: 'Spring Boot / OpenHTMLtoPDF' };
const env = { PATH: dirname(process.execPath) + ':/usr/bin:/bin', HOME: out, LANG: 'C.UTF-8',
  GRADLE_USER_HOME: process.env.GRADLE_USER_HOME || homedir() + '/.gradle',
  NG_CLI_ANALYTICS: 'false', CI: 'true', NO_COLOR: '1' };
let socket, browserSocket, sequence = 0, pdfNetwork, download, evaluate;

function start(command, args, cwd, log) {
  const child = spawn(command, args, { cwd, env, detached: true, stdio: ['ignore', 'pipe', 'pipe'] });
  const entry = { child, log, output: '', closed: false };
  child.stdout.on('data', data => { entry.output += data; });
  child.stderr.on('data', data => { entry.output += data; });
  entry.exited = new Promise(resolve => child.once('close', code => { entry.closed = true; resolve(code); }));
  children.push(entry);
  return entry;
}
async function until(predicate, duration = 25000) {
  const end = Date.now() + duration;
  while (Date.now() < end) {
    assert.equal(result.businessAttempts, 0);
    if (await predicate()) return;
    await new Promise(resolve => setTimeout(resolve, 50));
  }
  throw new Error('PDF_FLOW_TIMEOUT');
}
async function portFree(port) {
  return new Promise(resolve => {
    const server = net.createServer();
    server.once('error', () => resolve(false));
    server.listen(port, '127.0.0.1', () => server.close(() => resolve(true)));
  });
}
const call = (method, params = {}, channel = socket) => new Promise((resolve, reject) => {
  const id = ++sequence;
  const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP_TIMEOUT')); }, 20000);
  pending.set(id, response => {
    clearTimeout(timer);
    if (response.error) reject(new Error('CDP_ERROR')); else resolve(response.result);
  });
  channel.send(JSON.stringify({ id, method, params }));
});

try {
  assert(await portFree(18086)); assert(await portFree(14206));
  const backend = start('bash', ['./gradlew', '--offline', '--no-daemon', 'syntheticPdfDemo', '--console=plain'],
    root + '/backend', 'backend.log');
  const angular = start(process.execPath, ['node_modules/@angular/cli/bin/ng.js', 'serve',
    '--configuration=synthetic-pdf'], root + '/frontend', 'angular.log');
  await until(() => {
    assert(!backend.closed && !angular.closed);
    return backend.output.includes('Started Sigi4cDemoHost') && angular.output.includes('Compiled successfully.');
  }, 90000);
  result.stage = 'LOGIN';
  const browser = start('/usr/bin/brave-browser', ['--headless', '--window-size=1280,1000',
    '--no-first-run', '--no-default-browser-check', '--disable-background-networking', '--disable-component-update',
    '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
    '--user-data-dir=' + out + '/profile', 'about:blank'], root, 'browser.log');
  let port;
  await until(async () => {
    try { port = (await readFile(out + '/profile/DevToolsActivePort', 'utf8')).split('\n')[0]; return !!port; }
    catch (error) { if (error.code === 'ENOENT') return false; throw error; }
  });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  const version = await (await fetch(`http://127.0.0.1:${port}/json/version`)).json();
  browserSocket = new WebSocket(version.webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { browserSocket.onopen = resolve; browserSocket.onerror = reject; });
  const receive = ({ data }) => {
    const item = JSON.parse(data);
    if (item.method === 'Network.requestWillBeSent' && item.params.request.url.includes('/api/v1.0/')) {
      const r = item.params.request;
      requests.set(item.params.requestId, { method: r.method, path: new URL(r.url).pathname,
        source: item.params.type === 'XHR' ? 'angular-xhr' : 'browser-fetch' });
    }
    if (item.method === 'Network.responseReceived') {
      const r = requests.get(item.params.requestId);
      if (r) {
        result.responses.push({ ...r, status: item.params.response.status });
        if (r.path.endsWith('/technical-preview.pdf')) {
          result.pdfGets++;
          pdfNetwork = { id: item.params.requestId, status: item.params.response.status, source: r.source,
            headers: Object.fromEntries(Object.entries(item.params.response.headers)
              .filter(([key]) => /^(content-type|content-disposition|cache-control|x-content-type-options)$/i.test(key))
              .map(([key, value]) => [key.toLowerCase(), value])) };
        }
      }
    }
    if (item.method === 'Network.loadingFinished' && pdfNetwork?.id === item.params.requestId) pdfNetwork.finished = true;
    if (item.method === 'Browser.downloadWillBegin') download = { filename: item.params.suggestedFilename, guid: item.params.guid };
    if (item.method === 'Browser.downloadProgress' && download?.guid === item.params.guid) download.state = item.params.state;
    if (item.method === 'Fetch.requestPaused') {
      const { requestId, request } = item.params;
      const path = new URL(request.url).pathname;
      if (request.method !== 'GET' && !(path.endsWith('/dev/mock/session') && ['POST', 'DELETE'].includes(request.method))) {
        result.businessAttempts++;
        void call('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' });
      } else void call('Fetch.continueRequest', { requestId });
    }
    pending.get(item.id)?.(item); pending.delete(item.id);
  };
  socket.onmessage = receive;
  browserSocket.onmessage = receive;
  // Brave --incognito crea un contexto que Browser.setDownloadBehavior no encuentra.
  // Un contexto privado creado por CDP si permite configurar y observar la descarga.
  const context = await call('Target.createBrowserContext', {}, browserSocket);
  const target = await call('Target.createTarget', { url: 'about:blank',
    browserContextId: context.browserContextId }, browserSocket);
  socket.close();
  const privatePages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(privatePages.find(page => page.id === target.targetId).webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  socket.onmessage = receive;
  evaluate = async expression => {
    const response = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true, userGesture: true });
    assert(!response.exceptionDetails);
    return response.result.value;
  };
  const click = expression => until(() => evaluate(`(() => { const el=${expression};
    if(!el || el.disabled) return false; el.click(); return true; })()`));
  const button = label => click(`[...document.querySelectorAll('button')].find(el=>el.textContent.trim()===${JSON.stringify(label)})`);
  await call('Network.enable');
  await call('Fetch.enable', { patterns: [{ urlPattern: '*://127.0.0.1:14206/api/v1.0/*', requestStage: 'Request' }] });
  await call('Browser.setDownloadBehavior', { behavior: 'allow', downloadPath: out + '/downloads', eventsEnabled: true,
    browserContextId: context.browserContextId }, browserSocket);
  await call('Page.navigate', { url: origin + '/#/login' });
  await click("document.querySelector('p-dropdown .p-dropdown-trigger')");
  await click(`[...document.querySelectorAll('[role="option"]')].find(el=>el.textContent.includes('Docente Uno'))`);
  await button('Ingresar');
  await until(() => evaluate("!!document.querySelector('#internal-requests-title')"));
  await button('Ver certificados emitidos');
  await until(() => evaluate("document.querySelector('#internal-request-list')?.textContent.includes('SYNTHETIC-6A-CERT')"));
  result.stage = 'DETAIL';
  await click(`document.querySelector('button[aria-label="Ver detalle de solicitud 9101"]')`);
  await until(() => evaluate("!!document.querySelector('app-technical-pdf-preview')"));
  assert(await evaluate("document.querySelector('app-technical-pdf-preview').textContent.includes('SIN VALIDEZ INSTITUCIONAL')"));
  assert.equal(await evaluate("document.querySelector('#internal-request-list').textContent.includes('Solicitud N.º 9102')"), false);
  result.stage = 'ANGULAR_DOWNLOAD';
  await button('Descargar vista previa técnica PDF');
  await until(() => download?.state === 'completed' && pdfNetwork?.finished);
  assert.equal(result.pdfGets, 1);
  assert.equal(pdfNetwork.status, 200);
  assert.equal(pdfNetwork.source, 'angular-xhr');
  assert.equal(pdfNetwork.headers['content-type'], 'application/pdf');
  assert(pdfNetwork.headers['cache-control'].includes('no-store'));
  assert.equal(pdfNetwork.headers['x-content-type-options'], 'nosniff');
  assert.equal(download.filename, 'vista-previa-tecnica-solicitud-9101.pdf');
  assert.equal(pdfNetwork.headers['content-disposition'], `attachment; filename="${download.filename}"`);
  await until(() => evaluate("document.querySelector('app-technical-pdf-preview')?.textContent.includes('PDF descargada')"));
  const payload = await call('Network.getResponseBody', { requestId: pdfNetwork.id });
  const springBytes = Buffer.from(payload.body, payload.base64Encoded ? 'base64' : 'utf8');
  const savedBytes = await readFile(out + '/downloads/' + download.filename);
  assert(savedBytes.equals(springBytes));
  assert(savedBytes.length < 1_048_576 && savedBytes.subarray(0, 5).toString() === '%PDF-');
  const info = execFileSync('/usr/bin/pdfinfo', [out + '/downloads/' + download.filename], { encoding: 'utf8', timeout: 10000 });
  assert.match(info, /Pages:\s+1\b/); assert.match(info, /Page size:.*\(A4\)/);
  const text = execFileSync('/usr/bin/pdftotext', ['-layout', out + '/downloads/' + download.filename, '-'],
    { encoding: 'utf8', timeout: 10000 });
  for (const value of ['SYNTHETIC-6A-CERT', '9101', '8101', '9501', '2026-01-02T10:00:00.123456-05:00',
    '2026-01-03T12:00:00-05:00', 'SIN VALIDEZ INSTITUCIONAL', 'Sin firma']) assert(text.includes(value));
  assert(!text.includes('LAB4C-CERTIFICADO'));
  const screenshot = await call('Page.captureScreenshot', { format: 'png' });
  await writeFile(out + '/angular-pdf-downloaded.png', Buffer.from(screenshot.data, 'base64'), { mode: 0o600 });
  await writeFile(out + '/pdf-text.txt', text, { mode: 0o600 });
  result.download = { filename: download.filename, bytes: savedBytes.length,
    sha256: createHash('sha256').update(savedBytes).digest('hex'), equalsSpringResponse: true, pages: 1, paper: 'A4' };
  result.stage = 'REGISTERED_AND_LOGOUT';
  await button('Volver a solicitudes');
  await until(() => evaluate("!document.querySelector('.p-dialog')"));
  await button('Ver todas las solicitudes');
  await click(`document.querySelector('button[aria-label="Ver detalle de solicitud 9102"]')`);
  await until(() => evaluate("document.querySelector('.internal-request-detail')?.textContent.includes('no tiene un certificado emitido')"));
  assert.equal(await evaluate("!!document.querySelector('app-technical-pdf-preview')"), false);
  await button('Volver a solicitudes');
  await until(() => evaluate("!document.querySelector('.p-dialog')"));
  await button('Salir');
  await until(() => result.responses.some(r => r.method === 'DELETE' && r.path.endsWith('/dev/mock/session') && r.status === 204));
  assert(!result.responses.some(r => r.method === 'POST' && r.path.endsWith('/certificate-requests')));
  result.success = true;
  result.stage = 'COMPLETE';
} catch (error) {
  result.error = error.message === 'PDF_FLOW_TIMEOUT' ? error.message : 'PDF_FLOW_ASSERTION_OR_PROCESS_FAILURE';
  if (evaluate) {
    result.previewDiagnostic = await evaluate(`(() => ({
      previewText: document.querySelector('app-technical-pdf-preview')?.textContent,
      pdfButtonDisabled: [...document.querySelectorAll('button')].find(el=>el.textContent.includes('Descargar vista previa técnica PDF'))?.disabled
    }))()`);
    result.pdfResponse = pdfNetwork;
  }
  process.exitCode = 1;
} finally {
  socket?.close();
  browserSocket?.close();
  // Igual que el smoke existente: cerrar primero la JVM para vaciar los hooks de Tomcat/JPA/H2.
  const backend = children.find(entry => entry.log === 'backend.log');
  const javaPid = backend?.output.match(/Starting Sigi4cDemoHost.* with PID (\d+)/)?.[1];
  if (javaPid && !backend.closed) {
    try { process.kill(Number(javaPid), 'SIGTERM'); } catch (error) { if (error.code !== 'ESRCH') throw error; }
    await Promise.race([backend.exited, new Promise(resolve => setTimeout(resolve, 15000))]);
  }
  for (const entry of [...children].reverse()) {
    if (!entry.closed) {
      try { process.kill(-entry.child.pid, 'SIGTERM'); } catch (error) { if (error.code !== 'ESRCH') throw error; }
    }
  }
  await Promise.all(children.map(entry => Promise.race([
    entry.exited, new Promise(resolve => setTimeout(resolve, 15000)),
  ])));
  result.closure = {
    allChildProcessesClosed: children.every(entry => entry.closed),
    jpaClosed: !!backend?.output.includes('Closing JPA EntityManagerFactory'),
    h2Closed: !!backend?.output.includes('Shutting down embedded database'),
    portsFree: await portFree(18086) && await portFree(14206),
  };
  if (!Object.values(result.closure).every(Boolean)) { result.success = false; process.exitCode = 1; }
  // Las trazas HTTP contienen solo metodo/ruta/estado, nunca headers de sesion ni cuerpos de login.
  for (const entry of children) await writeFile(out + '/' + entry.log, entry.output, { mode: 0o600 });
  await writeFile(out + '/result.json', JSON.stringify(result, null, 2) + '\n', { mode: 0o600 });
  console.log(JSON.stringify({ success: result.success, stage: result.stage, closure: result.closure, evidence: out }, null, 2));
}
