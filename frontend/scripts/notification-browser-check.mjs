/**
 * Archivo: notification-browser-check.mjs. Modulo: certificados.
 * Flujo real entre dos sesiones aisladas, sondeo de 15 s y temas; solo procesos propios.
 */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, mkdir, readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import net from 'node:net';

const root=fileURLToPath(new URL('../../',import.meta.url));
const out=await mkdtemp('/tmp/opencode/sigi-notification-browser-');
await mkdir(`${out}/downloads`);
const children=[],channels=[],exceptions=[],requests=[];
const result={success:false,out,checks:[]};
async function until(label,predicate,duration=25000) {
  const end=Date.now()+duration;
  while(Date.now()<end) { try { if(await predicate())return; } catch {} await new Promise(r=>setTimeout(r,80)); }
  throw new Error('Timeout: '+label);
}
async function unusedPort() {
  const server=net.createServer(); await new Promise(r=>server.listen(0,'127.0.0.1',r));
  const port=server.address().port; await new Promise(r=>server.close(r)); return port;
}
function start(command,args,cwd,name,env=process.env) {
  const child=spawn(command,args,{cwd,env,detached:true,stdio:['ignore','pipe','pipe']});
  let log=''; for(const stream of [child.stdout,child.stderr])stream.on('data',data=>log+=data);
  const entry={child,name,log:()=>log,closed:new Promise(r=>child.once('close',r))};
  children.push(entry);return entry;
}
async function connect(url,name) {
  const socket=new WebSocket(url);
  await new Promise((resolve,reject)=>{socket.onopen=resolve;socket.onerror=reject;});
  let sequence=0,loads=0;
  const pending=new Map();
  const call=(method,params={})=>new Promise((resolve,reject)=>{
    const id=++sequence,timer=setTimeout(()=>{pending.delete(id);reject(new Error(method));},20000);
    pending.set(id,message=>{clearTimeout(timer);message.error?reject(new Error(JSON.stringify(message.error))):resolve(message.result);});
    socket.send(JSON.stringify({id,method,params}));
  });
  socket.onmessage=({data})=>{
    const message=JSON.parse(data);
    if(message.method==='Runtime.exceptionThrown')exceptions.push({name,...message.params.exceptionDetails});
    if(message.method==='Page.loadEventFired')loads++;
    if(message.method==='Network.requestWillBeSent')requests.push({actor:name,time:Date.now(),...message.params.request});
    if(message.method==='Fetch.requestPaused')void new Promise(r=>setTimeout(r,150))
      .then(()=>call('Fetch.continueRequest',{requestId:message.params.requestId}));
    pending.get(message.id)?.(message);pending.delete(message.id);
  };
  const evaluate=async expression=>{
    const response=await call('Runtime.evaluate',{expression,awaitPromise:true,returnByValue:true});
    assert(!response.exceptionDetails,JSON.stringify(response.exceptionDetails));return response.result.value;
  };
  const click=expression=>until('click '+expression,()=>evaluate(`(()=>{
    const element=${expression};if(!element||element.disabled)return false;element.click();return true;})()`));
  const button=label=>click(`[...document.querySelectorAll('button,a')].find(el=>el.textContent.trim()===${JSON.stringify(label)})`);
  const text=value=>until(value,()=>evaluate(`document.body.innerText.includes(${JSON.stringify(value)})`));
  const fill=(selector,value)=>until(selector,()=>evaluate(`(()=>{
    const el=document.querySelector(${JSON.stringify(selector)});if(!el||el.matches(':disabled'))return false;
    el.value=${JSON.stringify(value)};el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));return true;})()`));
  const bell=()=>click(`[...document.querySelectorAll('.notification-bell')].find(el=>el.getBoundingClientRect().width>0)`);
  const count=async()=>evaluate(`Number(document.querySelector('.notification-bell')?.getAttribute('aria-label').match(/, (\\d+) pendientes/)?.[1]||0)`);
  const screenshot=async filename=>{
    await until('settled',()=>evaluate(`document.getAnimations().every(a=>a.playState!=='running'||a.effect?.getTiming().iterations===Infinity)`));
    const shot=await call('Page.captureScreenshot',{format:'png'});await writeFile(`${out}/${filename}.png`,Buffer.from(shot.data,'base64'));
  };
  const channel={name,socket,call,evaluate,click,button,text,fill,bell,count,screenshot,loads:()=>loads};
  channels.push(channel);return channel;
}
let analyst,director;
try {
  const java=process.env.JAVA_HOME;assert(java,'Set JAVA_HOME to JDK 17.');
  const backend=start('bash',['./gradlew','--offline','--no-daemon','tutorFeedbackBrowserHost'],`${root}/backend`,'backend.log',
    {...process.env,PATH:`${java}/bin:${process.env.PATH}`});
  let backendPort;
  await until('H2 ready',()=>{backendPort=backend.log().match(/TUTOR_DEMO_PORT=(\d+)/)?.[1];return !!backendPort;},90000);
  const frontendPort=await unusedPort(),origin=`http://127.0.0.1:${frontendPort}`;
  const proxy=`${out}/proxy.json`;
  await writeFile(proxy,JSON.stringify({'/api/v1.0':{target:`http://127.0.0.1:${backendPort}`,secure:false,changeOrigin:true}}));
  start('npm',['start','--','--configuration=synthetic-pdf',`--port=${frontendPort}`,`--proxy-config=${proxy}`],`${root}/frontend`,'angular.log');
  await until('Angular ready',async()=>(await fetch(origin)).ok,90000);
  start(process.env.BROWSER_BIN||'/usr/bin/brave-browser',[
    '--headless','--no-sandbox','--disable-gpu','--no-first-run','--disable-background-networking','--disable-component-update',
    '--remote-debugging-address=127.0.0.1','--remote-debugging-port=0',
    '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost',`--user-data-dir=${out}/profile`,'about:blank',
  ],root,'browser.log');
  let debugPort;
  await until('browser ready',async()=>{debugPort=(await readFile(`${out}/profile/DevToolsActivePort`,'utf8')).split('\n')[0];return !!debugPort;});
  const browser=await connect((await(await fetch(`http://127.0.0.1:${debugPort}/json/version`)).json()).webSocketDebuggerUrl,'browser');
  const actor=async(name,label)=>{
    const {browserContextId}=await browser.call('Target.createBrowserContext');
    const {targetId}=await browser.call('Target.createTarget',{url:'about:blank',browserContextId});
    const pages=await(await fetch(`http://127.0.0.1:${debugPort}/json/list`)).json();
    const page=await connect(pages.find(page=>page.id===targetId).webSocketDebuggerUrl,name);
    await page.call('Page.enable');await page.call('Runtime.enable');await page.call('Network.enable');
    await page.call('Network.setBlockedURLs',{urls:['*://*.espe.edu.ec/*']});
    await page.call('Fetch.enable',{patterns:[{urlPattern:'*://*/assets/layout/styles/theme/theme-*/green/theme.css',requestStage:'Request'}]});
    await page.call('Emulation.setDeviceMetricsOverride',{width:1365,height:1000,deviceScaleFactor:1,mobile:false});
    await browser.call('Browser.setDownloadBehavior',{behavior:'allow',downloadPath:`${out}/downloads`,browserContextId});
    await page.call('Page.navigate',{url:origin+'/#/login'});
    await page.click(`document.querySelector('p-dropdown .p-dropdown-trigger')`);
    await page.click(`[...document.querySelectorAll('[role="option"]')].find(el=>el.textContent.includes(${JSON.stringify(label)}))`);
    await page.button('Ingresar');await page.text('Modo demostración');
    await until('bell ready',()=>page.evaluate(`!!document.querySelector('.notification-bell')`));
    return page;
  };
  analyst=await actor('analista-uno','Analista Uno');
  director=await actor('director-demo','Director administrativo');
  await analyst.button('Registrar caso externo');await analyst.text('Correo recibido');
  await analyst.fill('input[formcontrolname="sender"]','exdocente@example.test');
  await analyst.fill('input[formcontrolname="receivedAt"]','2026-01-01T09:00');
  await analyst.fill('input[formcontrolname="subject"]','Notificación de firma');
  await analyst.fill('textarea[formcontrolname="summary"]','Correo sintético para comprobar notificaciones reales');
  await analyst.button('Consultar solicitante');await analyst.text('Participaciones disponibles: 3');
  await analyst.click(`document.querySelector('input[aria-label="Seleccionar participación 8301"]')`);
  await analyst.button('Registrar caso');await analyst.button('Confirmar registro');await analyst.text('registrado.');
  await analyst.button('Listo');await analyst.button('Atender caso');await analyst.button('Iniciar atención');
  await analyst.text('Atención iniciada correctamente.');
  const caseId=await analyst.evaluate(`Number(location.hash.match(/casos\\/(\\d+)/)[1])`);
  result.caseId=caseId;
  await analyst.click(`document.querySelector('app-external-request-review button')`);
  await analyst.text('No hay revisiones registradas.');
  await analyst.fill('p-dialog select[formcontrolname="resolution"]','EMITIR');
  await analyst.button('Confirmar decisión');await analyst.text('Decisión registrada correctamente.');
  await analyst.click(`document.querySelector('[role="dialog"] .p-dialog-footer button')`);
  await until('review closed',()=>analyst.evaluate(`!document.querySelector('[role="dialog"]')`));
  await analyst.call('Page.navigate',{url:origin+'/#/certificados/casos'});
  await analyst.text('Mis casos asignados');
  const analystLoads=analyst.loads();
  const approvedAt=Date.now();
  await until('director automatic pending notice',async()=>await director.count()===1,30000);
  result.checks.push({kind:'director-poll',elapsedMs:Date.now()-approvedAt});

  const themeReady=(page,scheme)=>until('theme '+scheme,()=>page.evaluate(`(()=>{
    return document.querySelector('#theme-link').href.includes('theme-${scheme}')&&!document.querySelector('#theme-link-clone')
      &&getComputedStyle(document.documentElement).colorScheme==='${scheme}';})()`));
  const closePanel=async page=>{
    if(await page.evaluate(`!!document.querySelector('.notification-panel')`)) {
      await page.click(`document.querySelector('.notification-panel').closest('.p-overlaypanel').querySelector('.p-overlaypanel-close')`);
      await until('panel closed',()=>page.evaluate(`!document.querySelector('.notification-panel')`));
    }
  };
  const visual=async page=>{
    for(const [viewport,width,height]of[['desktop',1365,1000],['mobile',390,844]]) {
      await page.call('Emulation.setDeviceMetricsOverride',{width,height,deviceScaleFactor:1,mobile:false});
      for(const scheme of ['dark','light']) {
        await closePanel(page);
        await page.evaluate(`(()=>{
          const topbar=window.ng.getComponent(document.querySelector('app-topbar'));
          if(topbar.layoutService.config().colorScheme==='${scheme}')document.querySelector('.layout-topbar-mobile-button').click();
        })()`);
        await themeReady(page,scheme==='dark'?'light':'dark');
        await page.bell();
        await until('panel settled',()=>page.evaluate(`(()=>{
          const bell=[...document.querySelectorAll('.notification-bell')].find(el=>el.getBoundingClientRect().width);
          const component=bell&&window.ng.getComponent(bell.closest('app-notification-bell'));
          return component?.opened&&component.panel?.isOverlayAnimationInProgress===false
            &&document.getAnimations().every(a=>a.playState!=='running');
        })()`));
        const sample=await page.evaluate(`(async()=>{
          const panel=document.querySelector('.notification-panel'),overlay=panel.closest('.p-overlaypanel');
          const bell=[...document.querySelectorAll('.notification-bell')].find(el=>el.getBoundingClientRect().width);
          const contents=panel.innerText,frames=[],start=performance.now();let loadedAt;
          const toggle=document.querySelector('.layout-topbar-mobile-button');
          toggle.addEventListener('click',event=>event.stopPropagation(),{once:true});toggle.click();
          await new Promise(resolve=>{function frame(){
            const s=getComputedStyle(overlay),rect=overlay.getBoundingClientRect();
            frames.push({connected:panel.isConnected,bg:s.backgroundColor,color:getComputedStyle(panel).color,
              bell:getComputedStyle(bell).color,opacity:s.opacity,width:rect.width,height:rect.height,
              animations:overlay.getAnimations({subtree:true}).filter(a=>a.playState==='running').length});
            if(document.querySelector('#theme-link').href.includes('theme-${scheme}')&&!document.querySelector('#theme-link-clone')
              &&getComputedStyle(document.documentElement).colorScheme==='${scheme}'&&loadedAt===undefined)loadedAt=performance.now();
            if(performance.now()-start<10000&&(loadedAt===undefined||performance.now()-loadedAt<200))requestAnimationFrame(frame);else resolve();
          }requestAnimationFrame(frame);});
          const rect=overlay.getBoundingClientRect();
          return{frames,loaded:loadedAt!==undefined,unchanged:contents===panel.innerText,
            fits:rect.left>=0&&rect.right<=innerWidth+1&&rect.top>=0&&rect.bottom<=innerHeight+1
              &&document.documentElement.scrollWidth<=innerWidth+1};
        })()`);
        await writeFile(`${out}/visual-${page.name}-${viewport}-${scheme}.json`,JSON.stringify(sample,null,2));
        assert(sample.loaded&&sample.unchanged&&sample.fits,JSON.stringify(sample));
        assert(sample.frames.every(frame=>frame.connected&&frame.opacity==='1'&&frame.animations===0));
        assert.equal(new Set(sample.frames.map(frame=>frame.bg)).size,2);
        assert(new Set(sample.frames.map(frame=>frame.color)).size<=2);
        assert.equal(new Set(sample.frames.map(frame=>frame.bell)).size,1);
        await page.screenshot(`${page.name}-${viewport}-${scheme}`);
        result.checks.push({kind:'visual',actor:page.name,viewport,scheme,frames:sample.frames.length});
      }
    }
    await closePanel(page);
    await page.call('Emulation.setDeviceMetricsOverride',{width:1365,height:1000,deviceScaleFactor:1,mobile:false});
  };
  await visual(director);
  await director.bell();await director.button('Ir a firmas pendientes');await director.text('Certificados pendientes de firma');
  assert(await director.evaluate(`location.hash.endsWith('/certificados/firmas')`));
  await director.button('Confirmar firma');await director.button('Confirmar firma simulada');await director.text('Firma simulada confirmada.');
  await director.button('Listo');
  const signedAt=Date.now();
  await until('analyst automatic signed notice',async()=>await analyst.count()===1,30000);
  assert.equal(analyst.loads(),analystLoads,'Analyst page was manually reloaded');
  await until('director pending notice removed',async()=>await director.count()===0,30000);
  result.checks.push({kind:'signed-poll-without-reload',elapsedMs:Date.now()-signedAt});
  await director.bell();await director.text('No tienes notificaciones pendientes');await closePanel(director);
  await visual(analyst);
  await analyst.bell();await analyst.button('Abrir caso');await analyst.text('Descargar PDF');
  assert(await analyst.evaluate(`location.hash.endsWith('/certificados/casos/${caseId}')`));
  await analyst.button('Descargar PDF');
  const pdf=`${out}/downloads/certificado-demostracion-solicitud-10000.pdf`;
  await until('real external PDF',async()=>(await readFile(pdf)).subarray(0,5).toString()==='%PDF-');
  await analyst.bell();await analyst.button('Marcar como leído');
  await until('read counter cleared',async()=>await analyst.count()===0);
  await analyst.text('No tienes notificaciones pendientes');
  result.checks.push({kind:'notification-to-case-pdf-and-read',pdf});
  assert.equal(exceptions.length,0,JSON.stringify(exceptions));
  assert(!requests.some(req=>/^https?:/.test(req.url)&&!['127.0.0.1','localhost'].includes(new URL(req.url).hostname)));
  result.success=true;
} catch(error) {
  result.error=error.message;process.exitCode=1;
  for(const page of [analyst,director].filter(Boolean))try {
    await writeFile(`${out}/failure-${page.name}.txt`,await page.evaluate('document.body.innerText'));
    await page.screenshot(`failure-${page.name}`);
  } catch {}
} finally {
  for(const channel of channels)channel.socket.close();
  for(const entry of children.reverse()) {
    if(entry.child.exitCode===null)try{process.kill(-entry.child.pid,'SIGTERM');}catch{}
    await Promise.race([entry.closed,new Promise(r=>setTimeout(r,15000))]);
    await writeFile(`${out}/${entry.name}`,entry.log());
  }
  await writeFile(`${out}/requests.json`,JSON.stringify(requests,null,2));
  await writeFile(`${out}/exceptions.json`,JSON.stringify(exceptions,null,2));
  await writeFile(`${out}/result.json`,JSON.stringify(result,null,2));
  console.log(JSON.stringify(result,null,2));
}
