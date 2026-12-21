/**
 * Archivo: sigi4c-demo-browser-check.mjs. Modulo: certificados.
 * Verifica Angular con Brave/Chromium y la API H2 real; no instala herramientas.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));
const artifacts = await mkdtemp('/tmp/opencode/sigi-06f-browser-');
const children = [];
const responses = [];
const frontend = 'http://127.0.0.1:14206';
const api = `${frontend}/api/v1.0`;
let socket;
let evaluate;

function start(command, args, cwd, log) {
  const child = spawn(command, args, { cwd, detached: true, stdio: ['ignore', 'pipe', 'pipe'] });
  let output = '';
  child.on('error', error => { output += error.message; });
  for (const stream of [child.stdout, child.stderr]) stream.on('data', chunk => { output += chunk; });
  const exited = new Promise(resolve => { child.on('close', resolve); child.on('error', resolve); });
  children.push({ child, log, exited, output: () => output });
}

async function until(label, predicate, duration = 15000) {
  const end = Date.now() + duration;
  let failure;
  while (Date.now() < end) {
    try { if (await predicate()) return; } catch (error) { failure = error; }
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  throw new Error(`No se confirmó: ${label}`, { cause: failure });
}

try {
  // No reutilizar inadvertidamente un servidor o base que otro proceso tenga abiertos.
  for (const port of [18086, 14206]) {
    await assert.rejects(fetch(`http://127.0.0.1:${port}/`, { signal: AbortSignal.timeout(1000) }));
  }
  start('bash', ['./gradlew', 'sigi4cDemo', '--offline', '--args=--sigi4c.demo.enabled=true'],
    `${root}/backend`, 'backend.log');
  start('npm', ['run', 'start:4c-demo'], `${root}/frontend`, 'angular.log');
  await until('proxy local listo', async () => {
    const response = await fetch(`${api}/dev/mock/csrf`, { signal: AbortSignal.timeout(1500) });
    return response.ok && response.headers.get('set-cookie')?.startsWith('SIGI4C_DEMO_SESSION=');
  }, 90000);

  start(process.env.BROWSER_BIN || '/usr/bin/brave-browser', [
    '--headless', '--no-first-run', '--no-default-browser-check', '--disable-background-networking',
    '--disable-component-update', '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
    `--user-data-dir=${artifacts}/profile`, 'about:blank',
  ], root, 'browser.log');
  let port;
  await until('DevTools local', async () => {
    port = (await readFile(`${artifacts}/profile/DevToolsActivePort`, 'utf8')).split('\n')[0];
    return !!port;
  });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  const calls = new Map();
  let id = 0;
  socket.onmessage = ({ data }) => {
    const result = JSON.parse(data);
    if (result.method === 'Network.responseReceived' && result.params.response.url.includes('/api/v1.0/')) {
      responses.push({ path: new URL(result.params.response.url).pathname, status: result.params.response.status });
    }
    calls.get(result.id)?.(result);
    calls.delete(result.id);
  };
  const cdp = (method, params = {}) => new Promise(resolve => {
    calls.set(++id, resolve);
    socket.send(JSON.stringify({ id, method, params }));
  });
  evaluate = async expression => {
    const value = await cdp('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    if (value.error || value.result.exceptionDetails) throw new Error(JSON.stringify(value));
    return value.result.result.value;
  };
  const click = (expression, label) => until(label, () => evaluate(`(() => {
    const item = ${expression}; if (!item) return false; item.click(); return true;
  })()`));
  const button = label => click(`[...document.querySelectorAll('button')].find(el =>
    !el.disabled && el.textContent.trim() === ${JSON.stringify(label)})`, label);
  const text = (selector, value) => until(value, () => evaluate(
    `document.querySelector(${JSON.stringify(selector)})?.textContent.includes(${JSON.stringify(value)})`));
  const openBook = () => click(`[...document.querySelectorAll('button[aria-label="Ver detalle de Libro integral sin proyecto"]')]
    .find(el => el.closest('tr').textContent.includes('Autora'))`, 'detalle de la participacion 8104');
  const login = async label => {
    await click(`document.querySelector('p-dropdown .p-dropdown-trigger')`, 'selector de identidad');
    await click(`[...document.querySelectorAll('[role="option"]')].find(el => el.textContent.includes(${JSON.stringify(label)}))`,
      'identidad sintetica');
    await button('Ingresar');
    await text('body', 'Mis participaciones');
  };

  await cdp('Network.enable');
  await cdp('Network.setBlockedURLs', { urls: ['*://*.espe.edu.ec/*'] });
  await cdp('Page.navigate', { url: `${frontend}/#/login` });
  await login('Docente Uno');
  await text('body', 'Participaciones encontradas: 10');
  await button('Ver solicitudes');
  await text('#internal-request-list', 'SYNTHETIC-6A-CERT');
  await openBook();
  await text('app-participation-request', 'No hay una solicitud interna registrada');
  await button('Solicitar certificado');
  await button('Confirmar solicitud');
  await text('app-participation-request', 'Solicitud registrada en el entorno de prueba.');

  const replay = await evaluate(`(async () => {
    const csrf = await (await fetch('${api}/dev/mock/csrf')).json();
    const response = await fetch('${api}/private/me/certificate-requests', {
      method: 'POST', headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
      body: JSON.stringify({ participationId: 8104 }),
    });
    return { status: response.status, data: await response.json() };
  })()`);
  assert.equal(replay.status, 200);
  assert.equal(replay.data.participationId, 8104);
  assert.equal(replay.data.status, 'REGISTRADA');
  assert(responses.some(response => response.path.endsWith('/certificate-requests') && response.status === 201));
  await cdp('Page.reload');
  await text('body', 'Mis participaciones');
  await openBook();
  await text('app-participation-request', `Solicitud N.º ${replay.data.requestId} · Registrada`);
  await evaluate("document.querySelector('app-participation-request').scrollIntoView({block: 'center'})");
  const screenshot = await cdp('Page.captureScreenshot', { format: 'png' });
  await writeFile(`${artifacts}/registration.png`, Buffer.from(screenshot.result.data, 'base64'));

  const logoutStatus = await evaluate(`(async () => {
    const csrf = await (await fetch('${api}/dev/mock/csrf')).json();
    return (await fetch('${api}/dev/mock/session', { method: 'DELETE', headers: { [csrf.headerName]: csrf.token } })).status;
  })()`);
  assert.equal(logoutStatus, 204);
  await cdp('Page.navigate', { url: `${frontend}/#/login` });
  await cdp('Page.reload');
  await login('Docente Dos');
  await text('body', 'Participaciones encontradas: 2');
  const isolated = await evaluate(`(async () => {
    const me = await (await fetch('${api}/private/me')).json();
    const foreign = await fetch('${api}/private/me/participations/8104');
    const request = await fetch('${api}/private/me/certificate-requests/${replay.data.requestId}');
    return { name: me.displayName, foreign: foreign.status, request: request.status };
  })()`);
  assert.deepEqual(isolated, { name: 'Docente Dos', foreign: 404, request: 404 });
  console.log('PASS: Angular + launcher H2 real: login, portafolio, alta 201, seguimiento, repeticion 200, recarga y aislamiento 404.');
} catch (error) {
  if (evaluate) {
    try { await writeFile(`${artifacts}/failure.txt`, String(await evaluate("document.body.innerText"))); } catch {}
  }
  console.error(error);
  process.exitCode = 1;
} finally {
  socket?.close();
  // Gradle puede cancelar su JavaExec antes de vaciar el shutdown hook. Detener primero
  // la JVM propia permite comprobar el cierre de Tomcat, la fabrica privada y H2.
  const backend = children.find(entry => entry.log === 'backend.log');
  const javaPid = backend?.output().match(/Starting Sigi4cDemoHost.* with PID (\d+)/)?.[1];
  if (javaPid) {
    try {
      process.kill(Number(javaPid), 'SIGTERM');
      let timeout;
      await Promise.race([
        backend.exited,
        new Promise(resolve => { timeout = setTimeout(resolve, 12000); }),
      ]);
      clearTimeout(timeout);
    } catch {}
  }
  for (const { child } of [...children].reverse()) {
    if (child.exitCode === null && child.signalCode === null) {
      try { process.kill(-child.pid, 'SIGTERM'); } catch {}
    }
  }
  let shutdownTimeout;
  await Promise.race([
    Promise.all(children.map(entry => entry.exited)),
    new Promise(resolve => { shutdownTimeout = setTimeout(resolve, 15000); }),
  ]);
  clearTimeout(shutdownTimeout);
  await Promise.all(children.map(async entry => {
    await writeFile(`${artifacts}/${entry.log}`, entry.output());
  }));
  await writeFile(`${artifacts}/http-responses.json`, JSON.stringify(responses, null, 2));
  if (javaPid && (!backend.output().includes('Closing JPA EntityManagerFactory')
      || !backend.output().includes('Shutting down embedded database'))) {
    console.error('No se confirmo el cierre ordenado en el log del backend.');
    process.exitCode = 1;
  }
  console.log(`Evidencia local (solo datos sinteticos): ${artifacts}`);
}
