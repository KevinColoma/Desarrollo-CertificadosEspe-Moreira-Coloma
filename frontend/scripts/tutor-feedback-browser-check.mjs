/**
 * Archivo: tutor-feedback-browser-check.mjs. Modulo: certificados.
 * Recorrido tutor 2 sobre H2/Angular/Brave propios y puertos efimeros; solo cierra sus hijos.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, mkdir, readFile, writeFile, rename } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import net from 'node:net';

const root = fileURLToPath(new URL('../../', import.meta.url));
const artifacts = await mkdtemp('/tmp/opencode/sigi-tutor2-browser-');
await mkdir(`${artifacts}/downloads`);
const children = [], responses = [], requests = [], exceptions = [];
const result = { success: false, artifacts, checks: [] };
const dashboardOnly = process.argv.includes('--dashboard-only');
let socket, evaluate, call;
async function until(label, predicate, duration = 25000) {
  const end = Date.now() + duration;
  while (Date.now() < end) {
    try { if (await predicate()) return; } catch {}
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  throw new Error(`Timeout: ${label}`);
}
async function unusedPort() {
  const server = net.createServer();
  await new Promise((resolve, reject) => { server.once('error', reject); server.listen(0, '127.0.0.1', resolve); });
  const port = server.address().port;
  await new Promise(resolve => server.close(resolve));
  return port;
}
function start(command, args, cwd, log, env = process.env) {
  const child = spawn(command, args, { cwd, env, detached: true, stdio: ['ignore', 'pipe', 'pipe'] });
  let output = '';
  for (const stream of [child.stdout, child.stderr]) stream.on('data', chunk => { output += chunk; });
  const exited = new Promise(resolve => child.once('close', resolve));
  const entry = { child, exited, log, output: () => output };
  children.push(entry); return entry;
}
try {
  const java = process.env.JAVA_HOME;
  assert(java, 'Set JAVA_HOME to JDK 17.');
  const backend = start('bash', ['./gradlew', '--offline', '--no-daemon', 'tutorFeedbackBrowserHost'],
    `${root}/backend`, 'backend.log', { ...process.env, PATH: `${java}/bin:${process.env.PATH}` });
  let backendPort;
  await until('ephemeral H2 ready', () => { backendPort = backend.output().match(/TUTOR_DEMO_PORT=(\d+)/)?.[1]; return !!backendPort; }, 90000);
  const frontendPort = await unusedPort(), frontend = `http://127.0.0.1:${frontendPort}`;
  result.ports = { backend: Number(backendPort), frontend: frontendPort };
  const proxy = `${artifacts}/proxy.json`;
  await writeFile(proxy, JSON.stringify({ '/api/v1.0': { target: `http://127.0.0.1:${backendPort}`, secure: false, changeOrigin: true } }));
  start('npm', ['start', '--', '--configuration=synthetic-pdf', `--port=${frontendPort}`, `--proxy-config=${proxy}`], `${root}/frontend`, 'angular.log');
  await until('own Angular proxy ready', async () => (await fetch(`${frontend}/api/v1.0/dev/mock/csrf`,
    { signal: AbortSignal.timeout(1500) })).status === 200, 90000);
  start(process.env.BROWSER_BIN || '/usr/bin/brave-browser', [
    '--headless', '--no-sandbox', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
    '--disable-background-networking', '--disable-component-update', '--window-size=1365,1000',
    '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
    `--user-data-dir=${artifacts}/profile`, 'about:blank',
  ], root, 'browser.log');
  let port;
  await until('own browser ready', async () => { port = (await readFile(`${artifacts}/profile/DevToolsActivePort`, 'utf8')).split('\n')[0]; return !!port; });
  const pages = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  const pending = new Map(); let sequence = 0;
  call = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++sequence;
    const timer = setTimeout(() => { pending.delete(id); reject(new Error(`CDP timeout: ${method}`)); }, 15000);
    pending.set(id, message => { clearTimeout(timer); message.error ? reject(new Error(`CDP error: ${method}`)) : resolve(message.result); });
    socket.send(JSON.stringify({ id, method, params }));
  });
  socket.onmessage = ({ data }) => {
    const message = JSON.parse(data);
    if (message.method === 'Fetch.requestPaused') {
      // Hoja de tema con cache fria, solo para el recorrido focalizado del dashboard.
      void new Promise(resolve => setTimeout(resolve, 150))
        .then(() => call('Fetch.continueRequest', { requestId: message.params.requestId }));
    }
    if (message.method === 'Network.responseReceived') responses.push(message.params);
    if (message.method === 'Network.requestWillBeSent') requests.push(message.params.request);
    if (message.method === 'Runtime.exceptionThrown') exceptions.push(message.params.exceptionDetails);
    pending.get(message.id)?.(message); pending.delete(message.id);
  };
  evaluate = async expression => {
    const response = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    assert(!response.exceptionDetails, `Browser evaluation failed: ${expression}`);
    return response.result.value;
  };
  const click = async expression => until('click '+expression, () => evaluate(`(() => {
    const el = ${expression}; if (!el || el.disabled) return false; el.click(); return true;
  })()`));
  const button = label => click(`[...document.querySelectorAll('button,a.p-button')].find(el => el.textContent.trim() === ${JSON.stringify(label)})`);
  const text = value => until(value, () => evaluate(`document.body.innerText.includes(${JSON.stringify(value)})`));
  const gone = value => until('gone '+value, () => evaluate(`!document.body.innerText.includes(${JSON.stringify(value)})`));
  const fill = (selector, value) => until('field '+selector, () => evaluate(`(() => {
    const el=document.querySelector(${JSON.stringify(selector)}); if(!el || el.matches(':disabled')) return false;
    el.value=${JSON.stringify(value)}; el.dispatchEvent(new Event('input',{bubbles:true})); el.dispatchEvent(new Event('change',{bubbles:true})); return true; })()`));
  const screenshot = async name => {
    await until('visual transitions settled', () => evaluate(`document.getAnimations().every(a =>
      a.playState !== 'running' || a.effect?.getTiming().iterations === Infinity)`));
    const shot = await call('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false });
    await writeFile(`${artifacts}/${name}.png`, Buffer.from(shot.data, 'base64'));
  };
  const dialogReady = () => until('dialog visible', () => evaluate(`!!document.querySelector('[role="dialog"]')?.getBoundingClientRect().height`));
  const desktop = () => call('Emulation.setDeviceMetricsOverride', { width: 1365, height: 1000, deviceScaleFactor: 1, mobile: false });
  const mobile = () => call('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: false });
  const modalFits = async () => {
    await until('dialog fits viewport', () => evaluate(`(() => {
      const d=document.querySelector('[role="dialog"]'); if (!d) return false;
      const r=d.getBoundingClientRect(); return getComputedStyle(d).opacity==='1' && !d.getAnimations({subtree:true}).some(a=>a.playState==='running')
        && r.width>250 && r.left>=0 && r.right<=innerWidth+1
        && r.top>=0 && r.bottom<=innerHeight+1 && d.scrollWidth<=d.clientWidth+1;
    })()`));
  };
  const modalShots = async name => {
    await dialogReady(); await modalFits(); await screenshot(name+'-desktop');
    await mobile(); await modalFits(); await screenshot(name+'-mobile'); await desktop();
  };
  const waitResponse = async (suffix, prior = 0) => {
    let entry;
    await until('response '+suffix, () => { entry=responses.slice(prior).find(item => new URL(item.response.url).pathname.endsWith(suffix)); return !!entry; });
    return entry;
  };
  const responseJson = async entry => {
    const body = await call('Network.getResponseBody', { requestId: entry.requestId });
    return JSON.parse(body.base64Encoded ? Buffer.from(body.body,'base64').toString() : body.body);
  };
  const login = async label => {
    await call('Page.navigate', { url: `${frontend}/#/login` });
    await click(`document.querySelector('p-dropdown .p-dropdown-trigger')`);
    await click(`[...document.querySelectorAll('[role="option"]')].find(el => el.textContent.includes(${JSON.stringify(label)}))`);
    await button('Ingresar'); await text('Modo demostración');
  };
  const logout = async () => { await click(`document.querySelector('.topbar-logout')`); await gone('Modo demostración'); };
  const navigate = async path => { await call('Page.navigate', { url: `${frontend}/#${path}` }); };
  const review = async (requestId, resolution, reason) => {
    await click(`document.querySelector('app-external-request-review[ng-reflect-request-id="${requestId}"] button')`);
    await text('Historial de revisiones');
    await fill('p-dialog select[formcontrolname="resolution"]', resolution);
    await fill('p-dialog textarea[formcontrolname="reason"]', reason);
    await modalShots(`review-${resolution.toLowerCase()}`);
    const prior=responses.length; await button('Confirmar decisión');
    const entry=await waitResponse(`/requests/${requestId}/reviews`,prior);
    assert.equal(entry.response.status,200);
    const body=await responseJson(entry);
    await text('Decisión registrada correctamente.');
    await click(`document.querySelector('[role="dialog"] .p-dialog-footer button')`);
    await until('review closed',()=>evaluate(`!document.querySelector('[role="dialog"]')`));
    return body;
  };
  await call('Page.enable'); await call('Network.enable'); await call('Runtime.enable');
  await call('Network.setBlockedURLs', { urls: ['*://*.espe.edu.ec/*'] });
  if (dashboardOnly) {
    await call('Fetch.enable', { patterns: [
      { urlPattern: '*://*/assets/layout/styles/theme/theme-*/green/theme.css', requestStage: 'Request' },
    ] });
    await login('Director administrativo');
    await button('Resumen de investigación'); await text('Proyectos por departamento');
    const dashboard = await responseJson(await waitResponse('/director/dashboard'));
    assert.deepEqual([dashboard.totalProjects, dashboard.finishedProjects, dashboard.ongoingProjects], [8, 4, 4]);
    assert.deepEqual(dashboard.departments.map(item => item.department), ['Computación','Eléctrica','Exactas','Mecánica','Seguridad']);
    assert.deepEqual(dashboard.departments.map(item => item.projects), [2, 2, 1, 2, 1]);
    assert.equal(dashboard.departments.reduce((total, item) => total + item.projects, 0), 8);
    result.dashboard = dashboard;
    const themeReady = scheme => until('theme '+scheme, () => evaluate(`(()=>{
      const link=document.querySelector('#theme-link');
      return link.href.includes('theme-${scheme}')&&!document.querySelector('#theme-link-clone')
        &&getComputedStyle(document.documentElement).colorScheme==='${scheme}';
    })()`));
    const selectTheme = async scheme => {
      await evaluate(`(()=>{
        const topbar=window.ng.getComponent(document.querySelector('app-topbar'));
        if(topbar.layoutService.config().colorScheme!=='${scheme}')document.querySelector('.layout-topbar-mobile-button').click();
      })()`);
      await themeReady(scheme);
    };
    for (const [viewport, width, height] of [['desktop',1365,1000],['mobile',390,844]]) {
      await call('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false });
      for (const scheme of ['dark','light']) {
        await selectTheme(scheme==='dark'?'light':'dark');
        const sample = await evaluate(`(async()=>{
          const chart=document.querySelector('.department-chart'),svg=chart.querySelector('svg');
          const segmentNodes=[...chart.querySelectorAll('.department-segment')],legend=chart.querySelector('.department-legend');
          const contents=legend.innerText,frames=[],start=performance.now();
          let loadedAt;
          document.querySelector('.layout-topbar-mobile-button').click();
          await new Promise(resolve=>{
            function frame(){
              const box=svg.getBoundingClientRect(),root=getComputedStyle(document.documentElement);
              frames.push({
                connected:svg.isConnected&&segmentNodes.every(node=>node.isConnected),
                colors:segmentNodes.map(node=>getComputedStyle(node).stroke),
                paths:segmentNodes.map(node=>node.getAttribute('d')),
                totalFill:getComputedStyle(chart.querySelector('.doughnut-total')).fill,
                textColor:getComputedStyle(document.body).color,
                surface:root.getPropertyValue('--surface-overlay').trim(),
                width:box.width,height:box.height,
                opacity:getComputedStyle(svg).opacity,visibility:getComputedStyle(svg).visibility,
                animations:chart.getAnimations({subtree:true}).filter(a=>a.playState==='running').length
              });
              const loaded=document.querySelector('#theme-link').href.includes('theme-${scheme}')
                &&!document.querySelector('#theme-link-clone')&&root.colorScheme==='${scheme}';
              if(loaded&&loadedAt===undefined)loadedAt=performance.now();
              if(performance.now()-start<10000&&(loadedAt===undefined||performance.now()-loadedAt<200))requestAnimationFrame(frame);else resolve();
            }requestAnimationFrame(frame);
          });
          const box=svg.getBoundingClientRect(),chartBox=chart.getBoundingClientRect();
          return {frames,loaded:loadedAt!==undefined,legendUnchanged:legend.innerText===contents,
            legends:[...legend.querySelectorAll('li')].map(item=>item.innerText),
            kpis:[...document.querySelectorAll('.kpis article strong')].map(item=>Number(item.textContent)),
            segments:window.ng.getComponent(document.querySelector('app-director-demo')).departmentSegments,
            fits:chartBox.left>=0&&chartBox.right<=innerWidth+1&&box.width>150&&Math.abs(box.width-box.height)<1
              &&document.documentElement.scrollWidth<=innerWidth+1,
            columns:getComputedStyle(chart.querySelector('.department-distribution')).gridTemplateColumns};
        })()`);
        assert(sample.loaded && sample.legendUnchanged && sample.fits);
        assert.deepEqual(sample.kpis,[8,4,4]);
        assert.deepEqual(sample.segments.map(item=>item.offset),[0,25,50,62.5,87.5]);
        assert.deepEqual(sample.segments.map(item=>item.percentage),[25,25,12.5,25,12.5]);
        assert.equal(sample.legends.length,5);
        for (let index=0;index<5;index++) {
          assert(sample.legends[index].includes(dashboard.departments[index].department));
          assert(sample.legends[index].includes(dashboard.departments[index].projects+' proyecto'));
          assert(sample.legends[index].includes(dashboard.departments[index].projects/dashboard.totalProjects*100+' %'));
        }
        const first=sample.frames[0];
        assert.equal(new Set(sample.frames.map(frame=>frame.surface)).size,2,'Both actual theme surfaces must be sampled');
        assert(sample.frames.every(frame=>frame.connected&&frame.opacity==='1'&&frame.visibility==='visible'
          &&frame.animations===0&&frame.width===first.width&&frame.height===first.height&&frame.totalFill===frame.textColor));
        assert.equal(new Set(sample.frames.map(frame=>JSON.stringify(frame.colors))).size,1,'Doughnut colors flickered');
        assert.equal(new Set(sample.frames.map(frame=>JSON.stringify(frame.paths))).size,1,'Doughnut proportions changed with theme');
        assert.equal(new Set(first.colors).size,5);
        assert.equal(sample.segments.reduce((total,item)=>total+item.percentage,0),100);
        // El centro solo usa los dos colores finales, sin interpolaciones de tema.
        assert(new Set(sample.frames.map(frame=>frame.totalFill)).size<=2);
        await evaluate('window.scrollTo(0,0)');
        await screenshot(`dashboard-${viewport}-${scheme}`);
        await evaluate(`document.querySelector('.department-chart').scrollIntoView({block:'center'})`);
        await screenshot(`doughnut-${viewport}-${scheme}`);
        result.checks.push({viewport,scheme,...sample});
      }
    }
    assert(!requests.some(req=>new URL(req.url).pathname.includes('/api/')
      &&!['GET','HEAD'].includes(req.method)&&!new URL(req.url).pathname.endsWith('/dev/mock/session')),
      'Dashboard check must not mutate certificate data');
  } else {
  await call('Browser.setDownloadBehavior', { behavior: 'allow', downloadPath: `${artifacts}/downloads` });
  await login('Analista Uno'); await button('Registrar caso externo');
  await text('Correo recibido');
  await fill('input[formcontrolname="sender"]','exdocente@example.test');
  await fill('input[formcontrolname="receivedAt"]','2026-01-01T09:00');
  await fill('input[formcontrolname="subject"]','Demostración del tutor');
  await fill('textarea[formcontrolname="summary"]','Tres participaciones sintéticas para revisión');
  await button('Consultar solicitante'); await text('Participaciones disponibles: 3');
  for (const id of [8301,8302,8303]) await click(`document.querySelector('input[aria-label="Seleccionar participación ${id}"]')`);
  await button('Registrar caso'); await modalShots('registration');
  let prior=responses.length; await button('Confirmar registro');
  const created=await responseJson(await waitResponse('/reception/cases',prior));
  assert.equal(created.state,'ASIGNADO');
  const ids=Object.fromEntries(created.requests.map(item=>[item.participationId,item.requestId]));
  result.caseId=created.caseId; result.requestIds=ids;
  await text(`Caso ${created.caseId} registrado.`);
  await button('Listo'); await until('registration closed',()=>evaluate(`!document.querySelector('[role="dialog"]')`));
  await button('Atender caso'); await button('Iniciar atención'); await text('Atención iniciada correctamente.');
  const approved=await review(ids[8301],'EMITIR','Revisión favorable sintética');
  assert.equal(approved.state,'APROBADA'); assert.equal(approved.certificate,null);
  await review(ids[8302],'OBSERVAR','Precisar datos del libro');
  await review(ids[8303],'NO_EMITIR','Decisión negativa sintética');
  assert.equal(await evaluate(`[...document.querySelectorAll('button')].find(el=>el.textContent.trim()==='Cerrar caso').disabled`),true);
  await button('Registrar aclaración'); await text('Motivo OBSERVAR original:');
  await fill('p-dialog input[formcontrolname="reference"]','CORREO-ACL-TUTOR');
  await fill('p-dialog textarea[formcontrolname="summary"]','Se precisan los datos del libro sintético.');
  await modalShots('clarification');
  await button('Confirmar aclaración'); await text('Aclaración registrada.');
  await click(`document.querySelector('[role="dialog"] .p-dialog-footer button')`);
  await until('clarification closed',()=>evaluate(`!document.querySelector('[role="dialog"]')`));
  const second=await review(ids[8302],'EMITIR','Segunda revisión favorable');
  assert.equal(second.state,'APROBADA'); assert.equal(second.reviews.length,2);
  result.checks.push('Analista registra, atiende, observa, aclara y aprueba sin emitir ni cerrar.');
  await logout(); await login('Director administrativo');
  await button('Resumen de investigación'); await text('Proyectos por departamento');
  const dashboard=await responseJson(await waitResponse('/director/dashboard'));
   assert.deepEqual([dashboard.totalProjects,dashboard.finishedProjects,dashboard.ongoingProjects],[8,4,4]);
  await screenshot('dashboard-desktop'); await mobile(); await screenshot('dashboard-mobile'); await desktop();
  assert.equal(await evaluate(`document.body.innerText.includes('Registrar caso externo')`),false);
  await click(`[...document.querySelectorAll('a')].find(el=>el.textContent.trim()==='Pendientes de firma')`);
  await text('2 solicitud(es)');
  await screenshot('pending-signatures');
  for(const requestId of [ids[8301],ids[8302]]) {
    await click(`[...document.querySelectorAll('tbody tr')].find(row=>row.querySelector('strong')?.textContent.trim()==='${requestId}')?.querySelector('button')`);
    await modalShots(`signature-${requestId}`);
    prior=responses.length;
    await evaluate(`(() => {const b=[...document.querySelectorAll('[role="dialog"] button')].find(el=>el.textContent.trim()==='Confirmar firma simulada');b.click();b.click();})()`);
    const signed=await responseJson(await waitResponse(`/requests/${requestId}/signature`,prior));
    assert.equal(signed.confirmedBy,7602);
    assert.equal(requests.filter(req=>new URL(req.url).pathname.endsWith(`/requests/${requestId}/signature`)).length,1);
    await text('Firma simulada confirmada.'); await button('Listo');
    await until('signature closed',()=>evaluate(`!document.querySelector('[role="dialog"]')`));
  }
  await text('No hay certificados pendientes de firma.');
   result.checks.push('Dashboard 8/4/4; director confirma dos firmas, sin registro ni revisión de analista.');
  await logout(); await login('Analista Uno'); await navigate(`/certificados/casos/${created.caseId}`);
  await text('EMITIDA');
  for(const requestId of [ids[8301],ids[8302]]) {
    await click(`document.querySelector('app-external-request-review[ng-reflect-request-id="${requestId}"] button[ng-reflect-label="Descargar PDF"]')`);
    const file=`${artifacts}/downloads/certificado-demostracion-solicitud-${requestId}.pdf`;
    await until('external PDF saved',async()=> (await readFile(file)).subarray(0,5).toString()==='%PDF-');
    await rename(file,`${artifacts}/external-${requestId}.pdf`);
  }
  await button('Cerrar caso'); await modalShots('closure'); await button('Confirmar cierre');
  await text('Caso cerrado correctamente.'); await screenshot('closed-case');
  result.checks.push('Analista descarga dos PDF y cierra; se conservan cuatro revisiones y aclaración.');
  await logout(); await login('Docente Uno'); await text('Participaciones encontradas: 11');
  await click(`[...document.querySelectorAll('tbody tr')].find(row=>row.innerText.includes('Participación N.º 8104'))?.querySelector('button')`);
  await text('Detalle de participación'); await modalShots('internal-detail');
  await click(`document.querySelector('[role="dialog"] .p-dialog-header-close')`);
  await until('detail closed',()=>evaluate(`!document.querySelector('[role="dialog"]')`));
  for(const id of [8104,8105]) await click(`[...document.querySelectorAll('tbody tr')].find(row=>row.innerText.includes('Participación N.º ${id}'))?.querySelector('p-checkbox input')`);
  prior=responses.length; await button('Generar certificado');
  assert.equal((await waitResponse('/grouped-certificates/generate',prior)).response.status,200);
  const grouped=`${artifacts}/downloads/certificado-participaciones.pdf`;
  await until('grouped PDF saved',async()=> (await readFile(grouped)).subarray(0,5).toString()==='%PDF-');
  await rename(grouped,`${artifacts}/internal-grouped.pdf`);
  result.checks.push('Generación interna mixta aprobada conservada y modal de detalle responsive.');
  }
  assert(!requests.some(req=>/^https?:/.test(req.url) && !['127.0.0.1','localhost'].includes(new URL(req.url).hostname)));
  assert.equal(exceptions.length,0,JSON.stringify(exceptions));
  result.success=true;
} catch(error) {
  result.error=error.message; process.exitCode=1;
  if(evaluate) try { await writeFile(`${artifacts}/failure.txt`,await evaluate('document.body.innerText')); } catch {}
  if(call) try {
    const shot=await call('Page.captureScreenshot',{format:'png'});
    await writeFile(`${artifacts}/failure.png`,Buffer.from(shot.data,'base64'));
  } catch {}
} finally {
  if(socket) socket.close();
  for(const entry of children.reverse()) {
    if(entry.child.exitCode===null) try { process.kill(-entry.child.pid,'SIGTERM'); } catch {}
    await Promise.race([entry.exited,new Promise(resolve=>setTimeout(resolve,15000))]);
    await writeFile(`${artifacts}/${entry.log}`,entry.output());
  }
  await writeFile(`${artifacts}/exceptions.json`,JSON.stringify(exceptions,null,2));
  await writeFile(`${artifacts}/responses.json`,JSON.stringify(responses.map(({response})=>({url:response.url,status:response.status})),null,2));
  await writeFile(`${artifacts}/result.json`,JSON.stringify(result,null,2));
   console.log(JSON.stringify({ ...result, checks: dashboardOnly
     ? result.checks.map(({frames,segments,...check})=>({...check,
       segments:segments.map(({department,projects,percentage})=>({department,projects,percentage})),frames:frames.length})) : result.checks },null,2));
}
