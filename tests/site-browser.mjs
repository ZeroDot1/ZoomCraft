// SPDX-License-Identifier: AGPL-3.0-or-later
// Local Chrome checks for the published website. No external services are used.
import {spawn} from 'node:child_process';
import {createServer} from 'node:http';
import {readFile,mkdtemp,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {resolve,extname,join,sep} from 'node:path';
import assert from 'node:assert/strict';

const root=resolve('docs'), requests=[];
const types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.svg':'image/svg+xml',
 '.webp':'image/webp','.png':'image/png','.txt':'text/plain','.xml':'application/xml'};
const server=createServer(async(req,res)=>{
 try{
  const path=new URL(req.url,'http://localhost').pathname;
  const file=resolve(root,'.'+(path==='/'?'/index.html':decodeURIComponent(path)));
  if(!file.startsWith(root+sep)){res.writeHead(403).end();return}
  requests.push(path);
  const body=await readFile(file);
  res.writeHead(200,{'Content-Type':types[extname(file)]||'application/octet-stream',
   'Cache-Control':'public, max-age=60'}).end(body);
 }catch{res.writeHead(404).end()}
});
await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
const origin='http://127.0.0.1:'+server.address().port;
const profile=await mkdtemp(join(tmpdir(),'zoomcraft-site-'));
const chrome=spawn(process.env.CHROME||'/opt/google/chrome/chrome',[
 '--headless=new','--disable-background-networking','--disable-component-update','--disable-sync',
 '--no-first-run','--no-default-browser-check','--remote-debugging-port=0','--user-data-dir='+profile,'about:blank'
],{stdio:['ignore','ignore','pipe']});
const delay=ms=>new Promise(resolve=>setTimeout(resolve,ms));
let socket;
try{
 let stderr='',endpoint;
 chrome.stderr.on('data',chunk=>stderr+=chunk);
 for(let i=0;i<100&&!endpoint;i++){endpoint=stderr.match(/DevTools listening on ws:\/\/([^/]+)/)?.[1];if(!endpoint)await delay(100)}
 if(!endpoint)throw Error('Chrome failed to start: '+stderr.slice(-1000));
 const pages=await (await fetch('http://'+endpoint+'/json/list')).json();
 socket=new WebSocket(pages.find(p=>p.type==='page').webSocketDebuggerUrl);
 await new Promise((resolve,reject)=>{socket.onopen=resolve;socket.onerror=reject});
 let id=0;const pending=new Map(),errors=[],external=[];
 socket.onmessage=event=>{
  const msg=JSON.parse(event.data);
  if(msg.id){const p=pending.get(msg.id);if(p){pending.delete(msg.id);msg.error?p.reject(Error(msg.error.message)):p.resolve(msg.result)}}
  else if(msg.method==='Runtime.exceptionThrown')errors.push(msg.params.exceptionDetails.text);
  else if(msg.method==='Network.requestWillBeSent'&&!msg.params.request.url.startsWith(origin)
    && !msg.params.request.url.startsWith('data:'))external.push(msg.params.request.url);
 };
 const command=async(method,params={})=>await new Promise((resolve,reject)=>{
  const n=++id;pending.set(n,{resolve,reject});socket.send(JSON.stringify({id:n,method,params}));
 });
 const evaluate=async expression=>{
  const r=await command('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});
  if(r.exceptionDetails)throw Error(r.exceptionDetails.exception?.description||r.exceptionDetails.text);
  return r.result.value;
 };
 await command('Runtime.enable');await command('Page.enable');await command('Network.enable');
 await command('Page.addScriptToEvaluateOnNewDocument',{source:`
  window.__filterWrites=0;
  const original=CanvasRenderingContext2D.prototype.putImageData;
  CanvasRenderingContext2D.prototype.putImageData=function(...args){
   window.__filterWrites++;return original.apply(this,args);
  };
 `});
 await command('Emulation.setFocusEmulationEnabled',{enabled:true});
 await command('Page.navigate',{url:origin+'/index.html'});
 for(let i=0;i<100;i++){
  await delay(50);
  if(await evaluate("document.querySelector('#palette')?.options.length===22"))break;
 }
 assert.equal(await evaluate("document.querySelector('#palette').options.length"),22);
 for(let i=0;i<100&&!(await evaluate("document.readyState==='complete'"));i++)await delay(50);
 const checkSharing=async language=>{
  const result=await evaluate(`(()=>{
   const bar=document.querySelector('.share-bar'), host=bar.querySelector('[data-mastodon-host]');
   const link=bar.querySelector('[data-mastodon-link]');
   host.value='mastodon.social';host.dispatchEvent(new Event('input'));
   const valid=!link.hidden&&new URL(link.href).searchParams.get('text')===bar.dataset.shareText+' '+bar.dataset.shareUrl;
   host.value='javascript:alert(1)';host.dispatchEvent(new Event('input'));
   return {valid,invalid:link.hidden&&!link.hasAttribute('href'),text:bar.dataset.shareText,
    url:bar.dataset.shareUrl,icons:bar.querySelectorAll('img').length,
    belowActions:bar.previousElementSibling?.classList.contains('actions')};
  })()`);
  assert.ok(result.valid&&result.invalid&&result.icons===11&&result.belowActions);
  assert.ok(result.text.length<=100&&result.text.includes('#Android'));
  assert.equal(result.url,language==='de'?'https://zerodot1.github.io/ZoomCraft/de.html':'https://zerodot1.github.io/ZoomCraft/');
 };
 await checkSharing('en');
 await evaluate("document.querySelector('.mobile-nav').open=true;document.querySelector('.mobile-nav a[href=\"guide.html\"]').focus()");
 for(let i=0;i<60&&!requests.includes('/guide.html');i++)await delay(50);
 if(!requests.includes('/guide.html'))console.error('Prefetch diagnostic',requests,errors,await evaluate("({active:document.activeElement?.outerHTML,menu:document.querySelector('.mobile-nav').open,save:navigator.connection?.saveData,type:navigator.connection?.effectiveType,reduced:matchMedia('(prefers-reduced-data: reduce)').matches,origin:location.origin})"));
 assert.ok(requests.includes('/guide.html'),'intent prefetch');
 for(const width of [320,375,768,1280]){
  await command('Emulation.setDeviceMetricsOverride',{width,height:800,deviceScaleFactor:1,mobile:false});
  await delay(80);
  const d=await evaluate("({width:document.documentElement.clientWidth,scroll:document.documentElement.scrollWidth})");
  assert.ok(d.scroll<=d.width+1,JSON.stringify({width,...d}));
 }
 const modes=await evaluate(`(async()=>{
  const palette=document.querySelector('#palette'), canvas=document.querySelector('#sample');
  for(let mode=0;mode<22;mode++){
   const before=window.__filterWrites;
   palette.value=String(mode);palette.dispatchEvent(new Event('change'));
   if(mode!==0){
    const deadline=performance.now()+8000;
    while(window.__filterWrites===before&&performance.now()<deadline)
     await new Promise(r=>setTimeout(r,20));
    if(window.__filterWrites===before)throw Error('Filter did not finish: '+mode);
   }else await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)));
   if(!document.querySelector('#filter-description').textContent)throw Error('Missing description');
  }
  return canvas.getContext('2d').getImageData(0,0,1,1).data[3];
 })()`);
 assert.equal(modes,255);
 await command('Page.navigate',{url:origin+'/de.html'});
 for(let i=0;i<100;i++){await delay(50);if(await evaluate("document.documentElement.lang==='de'&&document.querySelector('#palette')?.options.length===22"))break}
 assert.equal(await evaluate("document.documentElement.lang"),'de');
 assert.equal(await evaluate("document.querySelector('#palette').options.length"),22);
 for(let i=0;i<100&&!(await evaluate("document.readyState==='complete'"));i++)await delay(50);
 await checkSharing('de');
 assert.deepEqual(errors,[]);assert.deepEqual(external,[]);
 console.log('Website browser checks passed for both languages, 22 filters, responsive widths and local prefetch');
}finally{
 socket?.close();chrome.kill();
 await new Promise(resolve=>chrome.once('close',resolve));
 await new Promise(resolve=>server.close(resolve));
 await rm(profile,{recursive:true,force:true});
}
