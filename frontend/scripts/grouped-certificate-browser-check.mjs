/**
 * Archivo: grouped-certificate-browser-check.mjs. Modulo: certificados.
 * Smoke focalizado Angular/H2 con Brave propio. Rechaza puertos ocupados y solo cierra sus hijos.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, mkdir, readFile, writeFile, rename } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import net from 'node:net';

const root = fileURLToPath(new URL('../../', import.meta.url));
const artifacts = await mkdtemp('/tmp/opencode/sigi-grouped-browser-');
await mkdir(`${artifacts}/downloads`);
const children = [];
const responses = [];
const requested = [];
let socket, call;
const frontend = 'http://127.0.0.1:14206';
const result = { success: false, variants: [], artifacts };

async function until(label, predicate, duration = 20000) {
  const end = Date.now() + duration;
  while (Date.now() < end) {
    try { if (await predicate()) return; } catch {}
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  throw new Error(`Timeout: ${label}`);
}
async function freePort(port) {
  const server = net.createServer();
  await new Promise((resolve, reject) => {
    server.once('error', reject);
    server.listen(port, '127.0.0.1', resolve);
  });
  await new Promise(resolve => server.close(resolve));
}
function start(command, args, cwd, log, env = process.env) {
  const child = spawn(command, args, { cwd, env, detached: true, stdio: ['ignore', 'pipe', 'pipe'] });
  let output = '';
  for (const stream of [child.stdout, child.stderr]) stream.on('data', chunk => { output += chunk; });
  const exited = new Promise(resolve => child.once('close', resolve));
  children.push({ child, exited, log, output: () => output });
}
try {
  for (const port of [18086, 14206]) await freePort(port);
  const java = process.env.JAVA_HOME;
  assert(java, 'Set JAVA_HOME to JDK 17.');
  start('bash', ['./gradlew', '--offline', '--no-daemon', 'syntheticPdfDemo'], `${root}/backend`, 'backend.log',
    { ...process.env, PATH: `${java}/bin:${process.env.PATH}` });
  start('npm', ['start', '--', '--configuration=synthetic-pdf'], `${root}/frontend`, 'angular.log');
  await until('synthetic proxy ready', async () => {
    const response = await fetch(`${frontend}/api/v1.0/dev/mock/csrf`, { signal: AbortSignal.timeout(1500) });
    return response.status === 200;
  }, 90000);
  start(process.env.BROWSER_BIN || '/usr/bin/brave-browser', [
    '--headless', '--no-sandbox', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
    '--disable-background-networking', '--disable-component-update', '--window-size=1365,1000',
    '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
    `--user-data-dir=${artifacts}/profile`, 'about:blank',
  ], root, 'browser.log');
  let port;
  await until('browser DevTools', async () => {
    port = (await readFile(`${artifacts}/profile/DevToolsActivePort`, 'utf8')).split('\n')[0];
    return !!port;
  });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  const pending = new Map();
  let sequence = 0;
  call = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++sequence;
    const timer = setTimeout(() => { pending.delete(id); reject(new Error(`CDP timeout: ${method}`)); }, 15000);
    pending.set(id, message => {
      clearTimeout(timer);
      if (message.error) reject(new Error(`CDP error: ${method}`));
      else resolve(message.result);
    });
    socket.send(JSON.stringify({ id, method, params }));
  });
  socket.onmessage = ({ data }) => {
    const message = JSON.parse(data);
    if (message.method === 'Network.responseReceived' && message.params.response.url.endsWith('/grouped-certificates/generate')) {
      responses.push(message.params.response);
    }
    if (message.method === 'Network.requestWillBeSent') requested.push(message.params.request.url);
    pending.get(message.id)?.(message);
    pending.delete(message.id);
  };
  const evaluate = async expression => {
    const response = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    assert(!response.exceptionDetails, 'Browser evaluation failed.');
    return response.result.value;
  };
  const click = async expression => until('click', () => evaluate(`(() => {
    const item = ${expression}; if (!item || item.disabled) return false; item.click(); return true;
  })()`));
  const button = label => click(`[...document.querySelectorAll('button')].find(el => el.textContent.trim() === ${JSON.stringify(label)})`);
  const text = value => until(value, () => evaluate(`document.body.innerText.includes(${JSON.stringify(value)})`));
  const select = id => click(`[...document.querySelectorAll('tbody tr')]
    .find(row => row.innerText.includes('Participación N.º ${id}'))?.querySelector('p-checkbox input')`);

  await call('Page.enable');
  await call('Network.enable');
  await call('Network.setBlockedURLs', { urls: ['*://*.espe.edu.ec/*'] });
  await call('Browser.setDownloadBehavior', { behavior: 'allow', downloadPath: `${artifacts}/downloads` });
  await call('Page.navigate', { url: `${frontend}/#/login` });
  await click(`document.querySelector('p-dropdown .p-dropdown-trigger')`);
  await click(`[...document.querySelectorAll('[role="option"]')].find(el => el.textContent.includes('Docente Uno'))`);
  await button('Ingresar');
  await text('Participaciones encontradas: 11');
  assert.equal(await evaluate(`document.body.innerText.includes('Solicitar certificado')`), false);
  assert.equal(await evaluate(`document.querySelector('app-internal-request-list') !== null`), false);
  for (const [name, ids] of [['project', [8111]], ['activities', [8104, 8108, 8109]], ['mixed', [8105, 8104]], ['retry', null]]) {
    if (ids) {
      const hasSelection = await evaluate(`document.querySelector('app-grouped-certificate button')?.disabled === false`);
      if (hasSelection) await button('Limpiar selección');
      for (const id of ids) await select(id);
    }
    const prior = responses.length;
    await evaluate(`(() => { const button = document.querySelector('app-grouped-certificate button');
      button.click(); button.click(); })()`);
    await until('one PDF response', () => responses.length === prior + 1);
    assert.equal(responses.at(-1).status, 200);
    const path = `${artifacts}/downloads/certificado-participaciones.pdf`;
    await until('one saved PDF', async () => (await readFile(path)).subarray(0, 5).toString() === '%PDF-');
    await rename(path, `${artifacts}/${name}.pdf`);
    const certificateId = Object.entries(responses.at(-1).headers)
      .find(([key]) => key.toLowerCase() === 'x-certificate-id')?.[1];
    result.variants.push({ name, ids, certificateId, status: 200 });
    await text('Certificado generado.');
  }
  assert.equal(result.variants[2].certificateId, result.variants[3].certificateId);
  const screenshot = await call('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
  await writeFile(`${artifacts}/portfolio.png`, Buffer.from(screenshot.data, 'base64'));
  assert(!requested.some(url => /^https?:/.test(url) && !['127.0.0.1', 'localhost'].includes(new URL(url).hostname)));
  result.success = true;
} catch (error) {
  result.error = error.message;
  process.exitCode = 1;
} finally {
  if (socket) socket.close();
  for (const entry of children.reverse()) {
    if (entry.child.exitCode === null) {
      try { process.kill(-entry.child.pid, 'SIGTERM'); } catch {}
    }
    await Promise.race([entry.exited, new Promise(resolve => setTimeout(resolve, 15000))]);
    await writeFile(`${artifacts}/${entry.log}`, entry.output());
  }
  await writeFile(`${artifacts}/result.json`, JSON.stringify(result, null, 2));
  console.log(JSON.stringify(result, null, 2));
}
