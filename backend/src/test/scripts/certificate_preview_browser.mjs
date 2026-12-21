/**
 * Archivo: certificate_preview_browser.mjs. Modulo: certificados.
 * Renderiza la vista tecnica sintetica y exporta un PDF de ensayo con Brave local.
 * Sin servidor, API, Oracle, firma ni motor PDF productivo; toda red del documento se bloquea.
 */
import assert from 'node:assert/strict';
import { spawn, execFileSync } from 'node:child_process';
import { readFile, writeFile, realpath } from 'node:fs/promises';
import { dirname } from 'node:path';

assert.equal(process.argv[2], '--synthetic-only');
const input = await realpath(process.argv[3]);
assert(input.startsWith('/tmp/opencode/'));
const out = dirname(input);
const html = await readFile(input, 'utf8');
assert(html.includes('data-template-version="metadata-v1"'));
assert(html.includes('SYNTHETIC-6A-CERT') && html.includes('SIN VALIDEZ INSTITUCIONAL'));
assert(!html.includes('LAB4C-CERTIFICADO'));

let browser, socket, exited, call;
const requests = [];
const result = { success: false, syntheticOnly: true, oracleContacted: false, institutionalPdf: false };
const pending = new Map();
let sequence = 0;

async function until(predicate) {
  const end = Date.now() + 15000;
  while (Date.now() < end) {
    if (await predicate()) return;
    await new Promise(resolve => setTimeout(resolve, 50));
  }
  throw new Error('PREVIEW_BROWSER_TIMEOUT');
}

try {
  browser = spawn('/usr/bin/brave-browser', [
    '--headless', '--window-size=1000,1100', '--incognito', '--no-first-run', '--no-default-browser-check',
    '--disable-background-networking', '--disable-component-update',
    '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1',
    '--user-data-dir=' + out + '/preview-profile', 'about:blank',
  ], { detached: true, stdio: 'ignore' });
  exited = new Promise(resolve => browser.once('close', resolve));
  let port;
  await until(async () => {
    try {
      port = (await readFile(out + '/preview-profile/DevToolsActivePort', 'utf8')).split('\n')[0];
      return !!port;
    } catch (error) {
      if (error.code === 'ENOENT') return false;
      throw error;
    }
  });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  call = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++sequence;
    const timeout = setTimeout(() => { pending.delete(id); reject(new Error('CDP_TIMEOUT')); }, 15000);
    pending.set(id, item => {
      clearTimeout(timeout);
      if (item.error) reject(new Error('CDP_FAILURE'));
      else resolve(item.result);
    });
    socket.send(JSON.stringify({ id, method, params }));
  });
  socket.onmessage = ({ data }) => {
    const item = JSON.parse(data);
    if (item.method === 'Network.requestWillBeSent') {
      requests.push({ method: item.params.request.method, scheme: new URL(item.params.request.url).protocol });
    }
    if (item.method === 'Fetch.requestPaused') {
      void call('Fetch.failRequest', { requestId: item.params.requestId, errorReason: 'BlockedByClient' });
    }
    pending.get(item.id)?.(item);
    pending.delete(item.id);
  };
  await call('Page.enable');
  await call('Network.enable');
  await call('Fetch.enable', { patterns: [{ urlPattern: '*', requestStage: 'Request' }] });
  const frame = await call('Page.getFrameTree');
  await call('Page.setDocumentContent', { frameId: frame.frameTree.frame.id, html });
  const rendered = await call('Runtime.evaluate', {
    expression: `(() => ({
      text: document.body.innerText,
      cells: [...document.querySelectorAll('td')].map(el => el.textContent),
      activeContent: document.querySelectorAll('script,img,iframe,form,a,object,embed').length,
      overflow: document.documentElement.scrollWidth > innerWidth
    }))()`,
    returnByValue: true,
  });
  assert(!rendered.exceptionDetails);
  const page = rendered.result.value;
  assert.equal(page.activeContent, 0);
  assert.equal(page.overflow, false);
  assert.deepEqual(page.cells, [
    '9101', '8101', '9501', 'SYNTHETIC-6A-CERT',
    '2026-01-02T10:00:00.123456-05:00', '2026-01-03T12:00:00-05:00',
  ]);
  assert(page.text.includes('SIN VALIDEZ INSTITUCIONAL') && page.text.includes('Sin firma'));
  const screenshot = await call('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true });
  await writeFile(out + '/preview.png', Buffer.from(screenshot.data, 'base64'), { mode: 0o600, flag: 'wx' });
  const printed = await call('Page.printToPDF', {
    printBackground: true, preferCSSPageSize: true, displayHeaderFooter: false,
  });
  const pdf = Buffer.from(printed.data, 'base64');
  assert(pdf.subarray(0, 8).toString().startsWith('%PDF-1.'));
  assert(pdf.subarray(-1024).toString().includes('%%EOF'));
  await writeFile(out + '/synthetic-preview.pdf', pdf, { mode: 0o600, flag: 'wx' });
  const info = execFileSync('/usr/bin/pdfinfo', [out + '/synthetic-preview.pdf'], { encoding: 'utf8', timeout: 10000 });
  const text = execFileSync('/usr/bin/pdftotext', ['-layout', out + '/synthetic-preview.pdf', '-'],
    { encoding: 'utf8', timeout: 10000 });
  assert.match(info, /Pages:\s+1\b/);
  assert.match(info, /Page size:.*\(A4\)/);
  for (const expected of ['SYNTHETIC-6A-CERT', '9101', '8101', '9501',
    '2026-01-02T10:00:00.123456-05:00', '2026-01-03T12:00:00-05:00', 'SIN VALIDEZ INSTITUCIONAL', 'Sin firma']) {
    assert(text.includes(expected));
  }
  assert(!text.includes('LAB4C-CERTIFICADO'));
  assert.equal(requests.length, 0);
  result.success = true;
  result.pdfBytes = pdf.length;
  result.pages = 1;
  result.paper = 'A4';
  result.metadataPreserved = true;
  result.watermarkPreserved = true;
  result.noActiveContent = true;
  await writeFile(out + '/pdf-text.txt', text, { mode: 0o600, flag: 'wx' });
  console.log('PASS vista HTML y PDF tecnico sintetico A4; sin red, firma ni Oracle:', out);
} catch (error) {
  result.error = error.message === 'PREVIEW_BROWSER_TIMEOUT' ? error.message : 'PREVIEW_ASSERTION_OR_CDP_FAILURE';
  process.exitCode = 1;
  console.error('FAIL vista tecnica sintetica:', out);
} finally {
  socket?.close();
  if (browser) {
    try { process.kill(-browser.pid, 'SIGTERM'); } catch (error) { if (error.code !== 'ESRCH') throw error; }
    await exited;
    result.browserClosed = true;
  }
  result.documentNetworkRequests = requests;
  await writeFile(out + '/result.json', JSON.stringify(result, null, 2) + '\n', { mode: 0o600, flag: 'wx' });
}
