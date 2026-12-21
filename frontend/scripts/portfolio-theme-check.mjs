/**
 * Archivo: portfolio-theme-check.mjs. Modulo: certificados.
 * Mide fondo, borde, outline y foco por frame: ambos temas, seleccion y panel.
 * Solo navegador propio y lecturas sobre un servidor ya iniciado; no lo detiene.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, readFile, writeFile } from 'node:fs/promises';

process.umask(0o077);
const origin = process.argv[2] || 'http://127.0.0.1:14206';
assert(/^http:\/\/127\.0\.0\.1:(14206|14208)$/.test(origin));
const expectedFixed = process.argv.includes('--expect-fixed');
const out = await mkdtemp('/tmp/opencode/sigi-portfolio-theme-');
const result = { success: false, expectedFixed, cases: [], filterReads: [], businessAttempts: 0, serversStopped: false };
const browser = spawn('/usr/bin/brave-browser', ['--headless', '--incognito', '--window-size=1280,1000',
  '--no-first-run', '--disable-background-networking', '--disable-component-update',
  '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
  '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
  '--user-data-dir=' + out + '/profile', 'about:blank'], { detached: true, stdio: 'ignore' });
const exited = new Promise(resolve => browser.once('close', resolve));
let socket, sequence = 0;
const calls = new Map();
async function until(predicate) {
  const end = Date.now() + 25000;
  while (Date.now() < end) {
    assert.equal(result.businessAttempts, 0);
    if (await predicate()) return;
    await new Promise(resolve => setTimeout(resolve, 50));
  }
  throw new Error('THEME_TIMEOUT');
}
try {
  let port;
  await until(async () => {
    try { port = (await readFile(out + '/profile/DevToolsActivePort', 'utf8')).split('\n')[0]; return !!port; }
    catch (error) { if (error.code === 'ENOENT') return false; throw error; }
  });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  const call = (method, params = {}) => new Promise(resolve => {
    calls.set(++sequence, resolve); socket.send(JSON.stringify({ id: sequence, method, params }));
  });
  socket.onmessage = ({ data }) => {
    const item = JSON.parse(data);
    if (item.method === 'Fetch.requestPaused') {
      const { request, requestId } = item.params;
      const url = new URL(request.url);
      if (request.method==='GET' && url.pathname.endsWith('/participations'))
        result.filterReads.push(Object.fromEntries(url.searchParams));
      if (request.method !== 'GET' && !new URL(request.url).pathname.endsWith('/dev/mock/session')) {
        result.businessAttempts++;
        void call('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' });
      } else void call('Fetch.continueRequest', { requestId });
    }
    calls.get(item.id)?.(item); calls.delete(item.id);
  };
  const evaluate = async expression => {
    const r = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    assert(!r.error && !r.result.exceptionDetails);
    return r.result.result.value;
  };
  const click = expression => until(() => evaluate(`(() => {const el=${expression};
    if(!el || el.disabled)return false;el.click();return true;})()`));
  await call('Fetch.enable', { patterns: [{ urlPattern: origin + '/api/v1.0/*', requestStage: 'Request' }] });
  await call('Page.bringToFront');
  await call('Emulation.setFocusEmulationEnabled', { enabled: true });
  await call('Page.navigate', { url: origin + '/#/login' });
  await click("document.querySelector('p-dropdown .p-dropdown-trigger')");
  await click(`[...document.querySelectorAll('[role="option"]')].find(el=>el.textContent.includes('Docente Uno'))`);
  await click(`[...document.querySelectorAll('button')].find(el=>el.textContent.trim()==='Ingresar')`);
  await until(() => evaluate("!!document.querySelector('#portfolio-title')"));
  for (const field of ['portfolio-category', 'portfolio-status']) {
    for (const selected of [false, true]) {
    for (const state of ['idle', 'focused', 'opened']) {
      await evaluate(`(async () => {
        const portfolio=window.ng.getComponent(document.querySelector('app-participation-portfolio'));
        for(const el of document.querySelectorAll('.portfolio-filters p-dropdown'))window.ng.getComponent(el).hide();
        portfolio.clearFilters();
        await new Promise(r=>setTimeout(r,150));
        const root=document.getElementById('${field}').closest('p-dropdown');
        if(${selected}) {
          root.querySelector('.p-dropdown-trigger').click();
          await new Promise(r=>setTimeout(r,180));
          root.querySelectorAll('[role="option"]')[1].click();
          await new Promise(r=>setTimeout(r,180));
        }
        if('${state}'==='opened')root.querySelector('.p-dropdown-trigger').click();
        else if('${state}'==='focused')document.getElementById('${field}').focus();
        else document.activeElement?.blur();
        await new Promise(r=>setTimeout(r,200));
      })()`);
      for (const to of ['dark', 'light']) {
        const data = await evaluate(`(async () => {
          const topbar=window.ng.getComponent(document.querySelector('app-topbar'));
          const service=topbar.layoutService;
          const target=document.getElementById('${field}').closest('p-dropdown').querySelector('.p-dropdown');
          const frames=[];const start=performance.now();
          const initialLabel=target.querySelector('.p-dropdown-label').textContent;
          service.setColorScheme('${to}');
          await new Promise(resolve=>{
            function sample(){
              const s=getComputedStyle(target);
              const panel=target.querySelector('.p-dropdown-panel');
              frames.push({background:s.backgroundColor,border:s.borderTopColor,
                borderWidth:s.borderTopWidth,outline:s.outline,shadow:s.boxShadow,transition:s.transitionProperty,
                placeholder:getComputedStyle(target.querySelector('.p-dropdown-label')).color,
                focused:target.classList.contains('p-focus'),panel:!!panel,
                panelBorder:panel?getComputedStyle(panel).borderColor:null,
                panelShadow:panel?getComputedStyle(panel).boxShadow:null});
              if(performance.now()-start<500)requestAnimationFrame(sample);else resolve();
            }requestAnimationFrame(sample);
          });
          return {frames,initialLabel,label:target.querySelector('.p-dropdown-label').textContent,
            href:document.getElementById('theme-link').getAttribute('href')};
        })()`);
        const colors = [...new Set(data.frames.map(frame => frame.background))];
        const distinct = name => [...new Set(data.frames.map(frame => frame[name]))];
        result.cases.push({ field, selected, state, to, colors,
          borders:distinct('border'),shadows:distinct('shadow'),outlines:distinct('outline'),
          panelBorders:distinct('panelBorder'),panelShadows:distinct('panelShadow'),
          focused: data.frames.at(-1).focused, label:data.label,
          panelObserved: data.frames.some(frame => frame.panel), transition: data.frames.at(-1).transition });
        assert(data.href.includes('theme-' + to));
        assert.equal(data.label,data.initialLabel,'Selection changed with the theme');
        assert.equal(data.frames.at(-1).focused,state!=='idle','Focus lost with the theme');
        if (state==='opened') assert(data.frames.every(frame => frame.panel));
        if (expectedFixed) {
          for(const name of ['background','border','shadow','outline','panelBorder','panelShadow'])
            assert(distinct(name).length<=2, 'Filter '+name+' interpolated while changing theme');
          assert.equal(distinct('borderWidth').length,1,'Border geometry changed');
        }
      }
    }
    }
  }
  assert(result.filterReads.some(query=>query.category==='PROYECTO'),'Category was not sent to the API');
  assert(result.filterReads.some(query=>query.participationStatus==='REGISTRADA'),'Status was not sent to the API');
  const image = await call('Page.captureScreenshot', { format: 'png' });
  await writeFile(out + '/filters.png', Buffer.from(image.result.data, 'base64'), { mode: 0o600 });
  result.success = true;
} catch (error) {
  result.error = error.message;
  process.exitCode = 1;
} finally {
  socket?.close();
  process.kill(-browser.pid, 'SIGTERM'); await exited;
  result.browserClosed = true;
  await writeFile(out + '/result.json', JSON.stringify(result, null, 2) + '\n', { mode: 0o600 });
  console.log(JSON.stringify({ success: result.success, cases: result.cases.length, businessAttempts:result.businessAttempts,
    maxBorderValues:Math.max(...result.cases.map(item=>item.borders.length)),
    maxFocusShadowValues:Math.max(...result.cases.map(item=>item.shadows.length)), evidence: out }, null, 2));
}
