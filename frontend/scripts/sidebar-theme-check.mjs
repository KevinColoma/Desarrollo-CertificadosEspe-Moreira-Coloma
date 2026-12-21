/**
 * Archivo: sidebar-theme-check.mjs. Modulo: certificados.
 * Navegador/Angular propios y API interceptada: sidebar por rol y viewport, sin backend.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import net from 'node:net';

const root = fileURLToPath(new URL('../../', import.meta.url));
const out = await mkdtemp('/tmp/opencode/sigi-sidebar-theme-');
const finalUx = process.argv.includes('--final-ux');
const chromeUi = process.argv.includes('--chrome-ui');
const result = { success: false, baseline: process.argv.includes('--baseline'), cases: [], uxChecks: [], apiRequests: [], out };
let reviewHistory = { caseId: 12000, requestId: 10000, state: 'REGISTRADA', certificate: null, clarification: null, reviews: [] };
const children = [];
let socket, call;
async function until(label, check, duration = 25000) {
  const end = Date.now() + duration;
  while (Date.now() < end) {
    try { if (await check()) return; } catch {}
    await new Promise(resolve => setTimeout(resolve, 80));
  }
  throw new Error('Timeout: ' + label);
}
function start(command, args, cwd, name) {
  const child = spawn(command, args, { cwd, detached: true, stdio: ['ignore', 'pipe', 'pipe'] });
  let output = '';
  for (const stream of [child.stdout, child.stderr]) stream.on('data', data => { output += data; });
  const entry = { child, name, output: () => output, exited: new Promise(resolve => child.once('close', resolve)) };
  children.push(entry); return entry;
}
const actors = {
  'docente-carlos': { displayName: 'Docente Uno', roles: ['DOCENTE'], permissions: ['VIEW_OWN_CONTEXT', 'VIEW_OWN_PARTICIPATIONS', 'VIEW_OWN_INTERNAL_REQUESTS', 'GENERATE_OWN_GROUPED_CERTIFICATE'] },
  'analista-uno': { displayName: 'Analista Uno', roles: ['ANALISTA'], permissions: ['VIEW_OWN_CONTEXT', 'VIEW_ASSIGNED_EXTERNAL_CASES', 'REGISTER_EXTERNAL_CASE', 'REVIEW_ASSIGNED_EXTERNAL_REQUEST'] },
  'director-demo': { displayName: 'Director Demo', roles: ['DIRECTOR_INVESTIGACION'], permissions: ['VIEW_OWN_CONTEXT', 'VIEW_DIRECTOR_DASHBOARD', 'CONFIRM_EXTERNAL_SIGNATURE'] },
};
try {
  const server = net.createServer();
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const port = server.address().port;
  await new Promise(resolve => server.close(resolve));
  const origin = `http://127.0.0.1:${port}`;
  start('npm', ['start', '--', '--configuration=synthetic-pdf', `--port=${port}`], `${root}/frontend`, 'angular.log');
  await until('own Angular ready', async () => (await fetch(origin)).ok, 90000);
  start(process.env.BROWSER_BIN || '/usr/bin/brave-browser', [
    '--headless', '--no-sandbox', '--disable-gpu', '--no-first-run', '--disable-background-networking',
    '--disable-component-update', '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',
    `--user-data-dir=${out}/profile`, 'about:blank',
  ], root, 'browser.log');
  let debugPort;
  await until('own browser', async () => {
    debugPort = (await readFile(`${out}/profile/DevToolsActivePort`, 'utf8')).split('\n')[0];
    return !!debugPort;
  });
  const pages = await (await fetch(`http://127.0.0.1:${debugPort}/json/list`)).json();
  socket = new WebSocket(pages.find(page => page.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  let id = 0, actor, pageLoads = 0;
  const pending = new Map();
  call = (method, params = {}) => new Promise((resolve, reject) => {
    const key = ++id, timer = setTimeout(() => { pending.delete(key); reject(new Error(method)); }, 20000);
    pending.set(key, message => {
      clearTimeout(timer); message.error ? reject(new Error(JSON.stringify(message.error))) : resolve(message.result);
    });
    socket.send(JSON.stringify({ id: key, method, params }));
  });
  socket.onmessage = ({ data }) => {
    const message = JSON.parse(data);
    if(message.method==='Page.loadEventFired') pageLoads++;
    if (message.method === 'Fetch.requestPaused') {
      const { request, requestId } = message.params;
      const path = new URL(request.url).pathname;
      if (path.includes('/assets/layout/styles/theme/')) {
        // Simula una hoja no cacheada/lenta para detectar cambios fuera de fase.
        void new Promise(resolve => setTimeout(resolve, 150))
          .then(() => call('Fetch.continueRequest', { requestId }));
        return;
      }
      let status = 200, body = {};
      result.apiRequests.push({ method: request.method, path });
      if (path.endsWith('/dev/mock/csrf')) body = { token: 'browser-test-token', headerName: 'X-XSRF-TOKEN' };
      else if (path.endsWith('/dev/mock/session')) {
        if (request.method === 'POST') actor = JSON.parse(request.postData).alias;
        else actor = undefined;
        status = 204;
      } else if (path.endsWith('/private/me')) {
        status = actor ? 200 : 401; body = actor ? { username: actor, ...actors[actor] } : {};
      } else if (path.endsWith('/participations')) {
        const query = new URL(request.url).searchParams, size = Number(query.get('size') || 20), page = Number(query.get('page') || 0);
        body = finalUx ? { items: Array.from({length: Math.min(size,55-page*size)}, (_,index)=>({
          participationId: 8100+page*size+index,category:'PROYECTO',name:'Proyecto sintético '+(page*size+index+1),
          participationStatus:'REGISTRADA',directProjectStatus:'EN_EJECUCION',functions:['Investigador'],startDate:null,endDate:null,
        })),page,size,totalElements:55,totalPages:Math.ceil(55/size)}
          : { items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 };
      } else if (path.endsWith('/administrative-cases')) {
        body = { content: [], page: 0, size: 20, totalElements: 0 };
      } else if (path.endsWith('/administrative-cases/12000')) {
        body={caseInfo:{caseId:12000,personId:7701,applicantName:'Exdocente Demo',state:'EN_REVISION',
          analystId:7603,analystName:'Analista Uno',subject:'Prueba UI',receivedAt:'2026-12-01T09:00:00'},
          summary:'Caso ficticio para probar UI',requests:[{requestId:10000,participationId:8301,state:reviewHistory.state,
            category:'PROYECTO',title:'Proyecto sintético',functions:['Investigador'],startDate:null,endDate:null}]};
      } else if (path.endsWith('/requests/10000/reviews')) {
        if(request.method==='POST') reviewHistory={...reviewHistory,state:'APROBADA',
          reviews:[{reviewId:13000,analystId:7603,reviewedAt:'2026-12-13T12:00:00',resolution:'EMITIR',reason:''}]};
        body=reviewHistory;
      } else if (path.endsWith('/director/dashboard')) {
        body = { totalProjects: 0, finishedProjects: 0, ongoingProjects: 0, departments: [] };
      } else if (path.endsWith('/director/pending-signatures')) {
        body = { content: [], totalElements: 0, page: 0, size: 20 };
      } else status = 404;
      const fulfill = () => call('Fetch.fulfillRequest', { requestId, responseCode: status,
        responseHeaders: [{ name: 'Content-Type', value: 'application/json' }],
        body: status === 204 ? '' : Buffer.from(JSON.stringify(body)).toString('base64') });
      if(finalUx && path.endsWith('/participations')) void new Promise(resolve=>setTimeout(resolve,350)).then(fulfill);
      else void fulfill();
    }
    if(message.method==='Page.javascriptDialogOpening') {
      result.uxChecks.push({kind:'discard-confirmation',message:message.params.message});
      void call('Page.handleJavaScriptDialog',{accept:false});
    }
    pending.get(message.id)?.(message); pending.delete(message.id);
  };
  const evaluate = async expression => {
    const value = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    assert(!value.exceptionDetails, JSON.stringify(value.exceptionDetails));
    return value.result.value;
  };
  const click = expr => until('click ' + expr, () => evaluate(`(() => {const el=${expr};if(!el || el.disabled)return false;el.click();return true;})()`));
  const text = value => until(value,()=>evaluate(`document.body.innerText.includes(${JSON.stringify(value)})`));
  const fill = (selector,value) => until('field '+selector,()=>evaluate(`(()=>{
    const el=document.querySelector(${JSON.stringify(selector)});if(!el||el.matches(':disabled'))return false;
    el.value=${JSON.stringify(value)};el.dispatchEvent(new Event('input',{bubbles:true}));
    el.dispatchEvent(new Event('change',{bubbles:true}));return true;})()`));
  const settled = () => until('visual settled',()=>evaluate(`document.getAnimations().every(a=>a.playState!=='running'||a.effect?.getTiming().iterations===Infinity)`));
  const themeLoaded = scheme => until('loaded theme '+scheme,()=>evaluate(`(()=>{
    const link=document.querySelector('#theme-link');
    return link.href.includes('theme-${scheme}')&&!document.querySelector('#theme-link-clone')
      &&getComputedStyle(document.documentElement).colorScheme==='${scheme}';
  })()`));
  const selectTheme = async scheme => {
    await evaluate(`(()=>{
      const topbar=window.ng.getComponent(document.querySelector('app-topbar'));
      if(topbar.layoutService.config().colorScheme!=='${scheme}') {
        const toggle=document.querySelector('.layout-topbar-mobile-button');
        toggle.addEventListener('click',event=>event.stopPropagation(),{once:true});
        toggle.click();
      }
    })()`);
    await themeLoaded(scheme);
  };
  await call('Page.enable');
  await call('Fetch.enable', { patterns: [
    { urlPattern: '*://*/api/v1.0/*', requestStage: 'Request' },
    { urlPattern: '*://*/assets/layout/styles/theme/theme-*/green/theme.css', requestStage: 'Request' },
  ] });
  await call('Network.enable');
  await call('Network.setBlockedURLs', { urls: ['*://*.espe.edu.ec/*'] });
  await call('Emulation.setFocusEmulationEnabled', { enabled: true });
  for (const [alias, label] of [
    ['docente-carlos', 'Docente Uno'],
    ['analista-uno', 'Analista Uno'],
    ['director-demo', 'Director administrativo'],
  ]) {
    if (actor) {
      await click(`document.querySelector('.topbar-logout')`);
      await until('logout', () => evaluate(`!!document.querySelector('p-dropdown') && !document.querySelector('app-sidebar')`));
    }
    await call('Emulation.setDeviceMetricsOverride', { width: 1365, height: 1000, deviceScaleFactor: 1, mobile: false });
    await call('Page.navigate', { url: origin + '/#/login' });
    await click(`document.querySelector('p-dropdown .p-dropdown-trigger')`);
    await click(`[...document.querySelectorAll('[role="option"]')].find(el=>el.textContent.includes('${label}'))`);
    await click(`[...document.querySelectorAll('button')].find(el=>el.textContent.trim()==='Ingresar')`);
    await until('sidebar', () => evaluate(`!!document.querySelector('.layout-sidebar')`));
    const menuLabel = alias === 'docente-carlos' ? 'Mi portafolio'
      : alias === 'analista-uno' ? 'Mis casos asignados' : 'Resumen de investigación';
    await click(`[...document.querySelectorAll('.layout-sidebar a')].find(el=>el.textContent.trim()==='${menuLabel}')`);
    for (const [viewport, width, height] of [['desktop', 1365, 1000], ['mobile', 390, 844]]) {
      await call('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false });
      if (viewport === 'mobile') {
        await click(`document.querySelector('.layout-menu-button')`);
        await until('mobile sidebar open', () => evaluate(`document.querySelector('.layout-container').classList.contains('layout-mobile-active')`));
      }
      if(chromeUi && !await evaluate(`!!document.querySelector('.profile-summary')`)) {
        await click(`document.querySelector('.layout-menu-profile > button')`);
      }
      await until('layout settled', () => evaluate(`document.getAnimations().every(a=>a.playState!=='running'||a.effect?.getTiming().iterations===Infinity)`));
      for (const scheme of ['dark', 'light']) {
        // Clic real de Angular (zona/evento), no mutacion de la senal desde CDP.
        // Partir del tema opuesto garantiza un cambio real incluso tras otro recorrido.
        await selectTheme(scheme==='dark'?'light':'dark');
        const samples = await evaluate(`(async () => {
          const sidebar=document.querySelector('.layout-sidebar'), menu=sidebar.querySelector('.layout-menu-container');
          if(${result.baseline})sidebar.style.background='var(--menu-bg)';
          const probe=document.createElement('div');
          probe.style.cssText='position:fixed;width:0;height:0;visibility:hidden;background:var(--surface-overlay)';
          document.body.appendChild(probe);
          const frames=[],events=[];
          const profile=sidebar.querySelector('.layout-menu-profile');
          const profileTargets=[profile,profile.querySelector('.profile-summary strong'),profile.querySelector('.profile-summary small'),
            ...profile.querySelectorAll('ul button,ul button i')].filter(Boolean);
          const topbarTargets=[...document.querySelectorAll('.topbar-profile,.topbar-profile .pi,.topbar-profile .font-semibold,.topbar-profile-roles,.topbar-logout,.topbar-logout .pi')];
          const paint=elements=>elements.map(el=>{const s=getComputedStyle(el);return {color:s.color,bg:s.backgroundColor,
            shadow:s.boxShadow,transition:s.transitionProperty,animations:el.getAnimations().map(a=>a.transitionProperty||'other')};});
          const log=e=>events.push({type:e.type,property:e.propertyName,target:e.target.className});
          for(const type of ['transitionrun','transitionend'])sidebar.addEventListener(type,log);
          const route=location.hash, contents=sidebar.innerText, start=performance.now();
          let loadedAt;
          const toggle=document.querySelector('.layout-topbar-mobile-button');
          // Aislar el cambio de color del cierre normal por clic fuera del drawer.
          toggle.addEventListener('click',event=>event.stopPropagation(),{once:true});
          toggle.click();
          await new Promise(resolve=>{
            function sample(){
              const s=getComputedStyle(sidebar),m=getComputedStyle(menu),r=sidebar.getBoundingClientRect();
              const hit=document.elementFromPoint(r.left+r.width/2,r.bottom-30);
              frames.push({bg:s.backgroundColor,surface:getComputedStyle(probe).backgroundColor,
                border:s.borderRightColor,shadow:s.boxShadow,
                transition:s.transitionProperty,duration:s.transitionDuration,transform:s.transform,
                x:r.x,y:r.y,width:r.width,height:r.height,menuBg:m.backgroundColor,
                hitInside:!!hit&&sidebar.contains(hit),
                animations:sidebar.getAnimations().map(a=>a.transitionProperty||a.animationName||'other'),
                profile:${chromeUi}?paint(profileTargets):[],topbar:${chromeUi}?paint(topbarTargets):[]});
               const loaded=document.querySelector('#theme-link').href.includes('theme-${scheme}')
                 &&!document.querySelector('#theme-link-clone')&&getComputedStyle(document.documentElement).colorScheme==='${scheme}';
               if(loaded&&loadedAt===undefined)loadedAt=performance.now();
               if(performance.now()-start<10000&&(loadedAt===undefined||performance.now()-loadedAt<200))requestAnimationFrame(sample);else resolve();
            }requestAnimationFrame(sample);
          });
          for(const type of ['transitionrun','transitionend'])sidebar.removeEventListener(type,log);
          probe.remove();
          return {frames,events,themeLoaded:loadedAt!==undefined,routeUnchanged:route===location.hash,menuUnchanged:contents===sidebar.innerText};
        })()`);
        const distinct = key => [...new Set(samples.frames.map(frame => JSON.stringify(frame[key])))].map(value => JSON.parse(value));
        result.cases.push({ alias, viewport, scheme, mismatchedFrames: samples.frames.filter(f=>f.bg!==f.surface).length,
          backgrounds: distinct('bg'), borders: distinct('border'),
          transforms: distinct('transform'), xs: distinct('x'), transition: distinct('transition'),
          events: samples.events, ...samples });
        assert(samples.routeUnchanged && samples.menuUnchanged);
        assert(samples.themeLoaded,'Requested theme CSS did not load');
        assert.equal(distinct('surface').length,2,'Both real theme surfaces must be sampled');
        assert(samples.frames.every(frame => frame.hitInside), 'Sidebar empty area became uncovered');
        if (process.argv.includes('--expect-fixed')) {
          assert(distinct('bg').length <= 2, 'Sidebar background interpolated');
          assert(distinct('border').length <= 2, 'Sidebar border interpolated');
          assert.equal(distinct('x').length, 1, 'Sidebar moved on theme change');
          assert(samples.frames.every(frame => !frame.animations.some(name => /color|background|shadow/.test(name))));
          assert(samples.frames.every(frame => frame.bg===frame.surface), 'Sidebar background is out of sync with loaded theme');
        }
        if(chromeUi) {
          for(const group of ['profile','topbar']) {
            const count=samples.frames[0][group].length;
            assert(count>0,group+' missing');
            for(let index=0;index<count;index++) {
              for(const property of ['color','bg','shadow']) {
                assert(new Set(samples.frames.map(frame=>frame[group][index][property])).size<=2,
                  group+' '+property+' interpolated');
              }
              assert(samples.frames.every(frame=>!frame[group][index].animations.some(name=>/color|background|shadow/.test(name))),
                group+' color transition active');
            }
          }
          assert(samples.frames.every(frame=>frame.profile[0].bg===frame.surface),'Profile background changed before theme CSS');
          for(const frame of samples.frames) {
            const light=frame.surface==='rgb(255, 255, 255)';
            const primary=light?'rgb(81, 92, 102)':'rgba(255, 255, 255, 0.87)';
            const secondary=light?'rgb(101, 115, 128)':'rgba(255, 255, 255, 0.6)';
            assert(frame.profile.slice(1).every((item,index)=>item.color===(index===1?secondary:primary)),
              'Profile identity/actions are out of sync with loaded theme');
            assert(frame.topbar.every((item,index)=>item.color===(light?'rgb(255, 255, 255)':
              index===3?'rgba(255, 255, 255, 0.6)':'rgba(255, 255, 255, 0.87)')),
              'Topbar identity/actions are out of sync with loaded theme');
          }
          // Los colores de identidad no deben pasar por negro durante el cambio de tema verde.
          assert(samples.frames.every(frame=>frame.topbar.every(item=>item.color!=='rgb(33, 37, 41)'&&item.color!=='rgb(108, 117, 125)')),
            'Intermediate light-theme text appeared on the green topbar');
          const aligned = await evaluate(`(()=>{
            const nav=document.querySelector('nav[aria-label^="Regreso"]');if(!nav)return {root:true};
            const button=nav.querySelector('button').getBoundingClientRect(),label=nav.querySelector('span.text-color-secondary').getBoundingClientRect();
            return {root:false,delta:Math.abs((button.top+button.bottom-label.top-label.bottom)/2),gap:label.left-button.right,
              count:document.querySelectorAll('nav[aria-label^="Regreso"] button').length};})()`);
          if(!aligned.root) { assert(aligned.delta<1);assert(aligned.gap>0);assert.equal(aligned.count,1); }
          result.uxChecks.push({kind:'header-ui',alias,viewport,scheme,alignment:aligned});
          if(viewport==='desktop') {
            const shot=await call('Page.captureScreenshot',{format:'png'});
            await writeFile(`${out}/header-${alias}-${scheme}.png`,Buffer.from(shot.data,'base64'));
          }
        }
      }
      const screenshot = await call('Page.captureScreenshot', { format: 'png' });
      await writeFile(`${out}/${alias}-${viewport}.png`, Buffer.from(screenshot.data, 'base64'));
      // La apertura/cierre debe mantener la transicion de movimiento.
      const movement = await evaluate(`(async()=>{
        const sidebar=document.querySelector('.layout-sidebar'),button=document.querySelector('.layout-menu-button');
        const start=sidebar.getBoundingClientRect().x;button.click();
        await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)));
        const animations=sidebar.getAnimations().map(a=>a.transitionProperty);
        await new Promise(r=>setTimeout(r,350));
        const end=sidebar.getBoundingClientRect().x;button.click();
        await new Promise(r=>setTimeout(r,350));
        return {start,end,animations};
      })()`);
      assert(movement.animations.includes('transform'), 'Sidebar movement animation was removed');
      assert(movement.end < movement.start, 'Sidebar did not close');
      if (viewport === 'mobile') await click(`document.querySelector('.layout-menu-button')`);
    }
    if(chromeUi) {
      const behavior = await evaluate(`(async()=>{
        const profile=document.querySelector('.layout-menu-profile'),button=profile.querySelector('button');
        const start=performance.now();button.click();
        await new Promise(resolve=>{const sample=()=>{if(!profile.querySelector('ul'))resolve();else requestAnimationFrame(sample);};requestAnimationFrame(sample);});
        return {closeMs:performance.now()-start,logoutPresent:!!document.querySelector('.topbar-logout')};
      })()`);
      assert(behavior.closeMs>=300&&behavior.closeMs<1500,'Profile expansion/collapse animation changed');
      assert(behavior.logoutPresent);
      result.uxChecks.push({kind:'profile-behavior',alias,...behavior});
    }
    const independent = await evaluate(`(async()=>{
      const service=window.ng.getComponent(document.querySelector('app-topbar')).layoutService;
      service.config.update(config=>({...config,menuTheme:'dark'}));
      await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)));
      const sidebar=document.querySelector('.layout-sidebar');
      const bg=getComputedStyle(sidebar).backgroundColor;
      service.config.update(config=>({...config,menuTheme:'light'}));
      return bg;
    })()`);
    assert.equal(independent,'rgb(42, 50, 61)','Independent dark menu color changed');
    if(finalUx) {
      await call('Emulation.setDeviceMetricsOverride',{width:1365,height:1000,deviceScaleFactor:1,mobile:false});
      await settled();
      for(const scheme of ['dark','light']) {
         await selectTheme(scheme);
        await click(`document.querySelector('.layout-menu-profile > button')`);
        await settled();
        const summary = await evaluate(`(()=>{
          const summary=document.querySelector('.profile-summary'),name=summary.querySelector('strong'),alias=summary.querySelector('small');
          return {direction:getComputedStyle(summary).flexDirection,gap:alias.getBoundingClientRect().top-name.getBoundingClientRect().bottom,
            name:name.textContent,alias:alias.textContent};})()`);
        assert.equal(summary.direction,'column');assert(summary.gap>0);assert.equal(summary.alias,alias);
        await click(`[...document.querySelectorAll('.layout-menu-profile button')].find(el=>el.textContent.includes('Ver perfil completo'))`);
        await text('Perfil del usuario');await settled();
        const before = await call('Page.captureScreenshot',{format:'png'});
        await writeFile(`${out}/profile-${alias}-${scheme}.png`,Buffer.from(before.data,'base64'));
        const duration = await evaluate(`(async()=>{
          const dialog=document.querySelector('[role="dialog"]'),start=performance.now();
          dialog.querySelector('.p-dialog-header-close').click();
          await new Promise(resolve=>{const sample=()=>{if(!document.querySelector('[role="dialog"]'))resolve();else requestAnimationFrame(sample);};requestAnimationFrame(sample);});
          return performance.now()-start;})()`);
        assert(duration>=200&&duration<1500,'Dialog close duration: '+duration);
        result.uxChecks.push({kind:'profile-and-dialog',alias,scheme,summary,closeMs:duration});
      }
      if(alias==='docente-carlos') {
        await call('Page.navigate',{url:origin+'/#/certificados'});await text('Participaciones encontradas: 55');
        for(const scheme of ['dark','light']) {
           await selectTheme(scheme);
          for(const size of [50,10,20]) {
            await click(`document.querySelector('.p-paginator .p-dropdown-trigger')`);
            const sample = await evaluate(`(async()=>{
              const footer=document.querySelector('.layout-footer'),position=()=>footer.getBoundingClientRect().top+scrollY;
              const before=position(),frames=[];
              [...document.querySelectorAll('[role="option"]')].find(el=>el.textContent.trim()==='${size}').click();
              const start=performance.now();await new Promise(resolve=>{const frame=()=>{
                frames.push(position());if(performance.now()-start<700)requestAnimationFrame(frame);else resolve();};requestAnimationFrame(frame);});
              return {before,after:position(),minimum:Math.min(...frames),maximum:Math.max(...frames)};
            })()`);
            assert(sample.minimum>=Math.min(sample.before,sample.after)-1,'Footer collapsed while loading');
            assert(sample.maximum<=Math.max(sample.before,sample.after)+1,'Footer overshot while loading');
            result.uxChecks.push({kind:'footer',scheme,size,...sample});
          }
        }
      }
      if(alias==='analista-uno') {
        for(const scheme of ['dark','light']) {
          reviewHistory={caseId:12000,requestId:10000,state:'REGISTRADA',certificate:null,clarification:null,reviews:[]};
          await call('Page.navigate',{url:origin+'/#/certificados/casos/12000'});
          const previousLoad = pageLoads;
          await call('Page.reload');
          await until('page reloaded',()=>pageLoads>previousLoad);
          await text('Proyecto sintético');
           await selectTheme(scheme);
          await click(`document.querySelector('app-external-request-review button')`);await text('Historial de revisiones');
          assert.equal(await evaluate(`document.querySelector('.p-inline-message-warn')!==null`),false);
          await fill('p-dialog select[formcontrolname="resolution"]','OBSERVAR');
          await click(`[...document.querySelectorAll('button')].find(el=>el.textContent.trim()==='Confirmar decisión')`);
          await text('El motivo es obligatorio');
          assert(await evaluate(`!!document.querySelector('.p-inline-message-warn .p-inline-message-icon')`));
          // Forzar el regreso con el modal abierto representa tambien el boton atras del navegador.
          await evaluate(`window.ng.getComponent(document.querySelector('app-module-navigation')).back()`);
          assert(await evaluate(`location.hash.includes('/casos/12000')`));
          assert(result.uxChecks.some(check=>check.kind==='discard-confirmation'));
          await settled();
          let shot=await call('Page.captureScreenshot',{format:'png'});
          await writeFile(`${out}/review-warning-${scheme}.png`,Buffer.from(shot.data,'base64'));
          await fill('p-dialog select[formcontrolname="resolution"]','EMITIR');
          await click(`[...document.querySelectorAll('button')].find(el=>el.textContent.trim()==='Confirmar decisión')`);
          await text('Decisión registrada correctamente.');
          assert(await evaluate(`!!document.querySelector('.p-inline-message-success .p-inline-message-icon')`));
          shot=await call('Page.captureScreenshot',{format:'png'});
          await writeFile(`${out}/review-success-${scheme}.png`,Buffer.from(shot.data,'base64'));
          await click(`document.querySelector('[role="dialog"] .p-dialog-footer button')`);
          await until('review closed',()=>evaluate(`!document.querySelector('[role="dialog"]')`));
          result.uxChecks.push({kind:'review-messages-and-discard',scheme});
        }
      }
    }
  }
  assert(!result.apiRequests.some(req => !['GET','DELETE'].includes(req.method) && !req.path.endsWith('/dev/mock/session')
    && !(finalUx && req.path.endsWith('/requests/10000/reviews'))));
  if(result.baseline) assert(result.cases.some(item=>item.mismatchedFrames>0),'Did not reproduce the old background desynchronization');
  result.success = true;
} catch (error) {
  result.error = error.message; process.exitCode = 1;
  if(call) try {
    const dom = await call('Runtime.evaluate', {expression:'document.body.innerText',returnByValue:true});
    await writeFile(`${out}/failure.txt`,dom.result.value);
  } catch {}
}
finally {
  socket?.close();
  for (const entry of children.reverse()) {
    if (entry.child.exitCode === null) try { process.kill(-entry.child.pid, 'SIGTERM'); } catch {}
    await Promise.race([entry.exited, new Promise(resolve => setTimeout(resolve, 15000))]);
    await writeFile(`${out}/${entry.name}`, entry.output());
  }
  await writeFile(`${out}/result.json`, JSON.stringify(result, null, 2));
  console.log(JSON.stringify({ success: result.success, cases: result.cases.length, uxChecks:result.uxChecks.length,error: result.error, out,
    backgrounds: result.cases.map(c=>({alias:c.alias,viewport:c.viewport,scheme:c.scheme,
      colors:c.backgrounds.length,mismatchedFrames:c.mismatchedFrames,events:c.events})) },null,2));
}
